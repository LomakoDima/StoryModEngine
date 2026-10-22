import com.dimalab.storymodengine.client.model.animator.AnimationControllerLayerSpec;
import com.dimalab.storymodengine.client.model.animator.AnimationControllerStateSpec;
import com.dimalab.storymodengine.client.model.animator.AnimatorLayerSpec;
import com.dimalab.storymodengine.client.model.animator.AnimatorPresets;
import com.dimalab.storymodengine.client.model.animator.ClipAnimationLayerSpec;
import com.dimalab.storymodengine.client.model.animator.ProceduralBoneTransformSpec;
import com.dimalab.storymodengine.client.model.animator.ProceduralLayerSpec;
import com.dimalab.storymodengine.client.model.animator.StandardPlayerAnimatorPreset;
import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext;
import com.dimalab.storymodengine.client.model.animator.expr.AnimExpr;
import com.dimalab.storymodengine.common.model.AnimationClip;
import com.dimalab.storymodengine.common.model.AnimationData;
import com.dimalab.storymodengine.common.model.ModelDefinition;
import com.dimalab.storymodengine.common.model.ModelMetadata;
import com.dimalab.storymodengine.common.model.ModelMetadataLoader;
import com.dimalab.storymodengine.common.model.ModelNode;
import com.dimalab.storymodengine.common.model.anim.AnimationLibrary;
import com.dimalab.storymodengine.common.model.gltf.GltfModelParser;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public class AnimLibCheck {

    static final Path RES = Path.of(System.getProperty("sme.root", "../..")).resolve("src/main/resources/assets/storymodengine/storymodengine");
    static int checks = 0;
    static int failures = 0;

    static void check(boolean ok, String message) {
        checks++;
        if (!ok) {
            failures++;
            if (failures < 40) System.out.println("FAIL " + message);
        }
    }

    static AnimationLibrary library(String name) throws Exception {
        String json = Files.readString(RES.resolve("animations/" + name + ".smeanim"));
        return AnimationLibrary.parse(new ResourceLocation("storymodengine", name), JsonParser.parseString(json).getAsJsonObject());
    }

    static ModelDefinition model(String name) throws Exception {
        byte[] bytes = Files.readAllBytes(RES.resolve("models/" + name + ".gltf"));
        byte[] meta = Files.readAllBytes(RES.resolve("models/" + name + ".gltf.smemeta"));
        ResourceLocation id = new ResourceLocation("storymodengine", "storymodengine/models/" + name + ".gltf");
        ModelMetadata metadata = ModelMetadataLoader.parse(id, meta);
        return GltfModelParser.parse(id, bytes, null, metadata);
    }

    static Quaternionf vanilla(double x, double y, double z) {
        return new Quaternionf().rotateZ((float) z).rotateY((float) -y).rotateX((float) -x);
    }

    static double angle(Quaternionf a, Quaternionf b) {
        double dot = Math.abs(a.x * b.x + a.y * b.y + a.z * b.z + a.w * b.w);
        return Math.toDegrees(2 * Math.acos(Math.min(1.0, dot)));
    }

    static Quaternionf boneAt(ModelDefinition definition, AnimationClip clip, String bone, float phase) {
        ModelNode node = definition.nodeByName(bone);
        AnimationData data = clip.nodes().get(node.index());
        if (data == null || data.rotation == null) return null;
        return data.rotation.sample(phase * clip.duration());
    }

    static void compare(ModelDefinition def, AnimationClip clip, String bone, float phase, Quaternionf expected, String label) {
        Quaternionf actual = boneAt(def, clip, bone, phase);
        check(actual != null, label + " missing bone " + bone);
        if (actual == null) return;
        double err = angle(actual, expected);
        worst = Math.max(worst, err);
        check(err <= 0.5, String.format("%s %s phase %.3f error %.3f deg", label, bone, phase, err));
    }

    static double worst = 0;

    public static void main(String[] args) throws Exception {
        AnimationLibrary vanilla = library("player_vanilla");
        System.out.println("library clips: vanilla " + vanilla.clips().size());

        for (String modelName : new String[]{"player_model", "player_model_slim"}) {
            ModelDefinition def = model(modelName);
            check(def.metadata().animationLibraries().contains(new ResourceLocation("storymodengine", "player_vanilla")),
                    modelName + " smemeta should list the vanilla library");
            Map<String, AnimationClip> clips = new LinkedHashMap<>();
            for (AnimationClip clip : def.animations()) clips.put(clip.name(), clip);
            Set<String> authored = new HashSet<>(clips.keySet());
            for (AnimationLibrary lib : new AnimationLibrary[]{vanilla}) {
                for (AnimationLibrary.Clip clip : lib.clips().values()) {
                    for (String bone : clip.bones().keySet()) {
                        check(def.nodeByName(bone) != null, modelName + ": " + clip.name() + " targets missing bone " + bone);
                    }
                    if (!clips.containsKey(clip.name())) clips.put(clip.name(), AnimationLibrary.bake(clip, def));
                }
            }
            if (authored.contains("sneak")) {
                check(clips.get("sneak") == def.animations().stream().filter(c -> c.name().equals("sneak")).findFirst().orElse(null),
                        modelName + ": the authored sneak must win over the library one");
            } else {
                check(clips.containsKey("sneak"), modelName + ": the library must fill the missing sneak clip");
            }

            for (AnimatorLayerSpec spec : AnimatorPresets.get(StandardPlayerAnimatorPreset.ID)) {
                AnimEvalContext context = new AnimEvalContext();
                AnimExpr.evalFloat(spec.weight(), context, 0f);
                if (spec instanceof ClipAnimationLayerSpec clip) {
                    check(clips.containsKey(clip.animation()), modelName + ": preset layer " + clip.id() + " needs clip " + clip.animation());
                    if (clip.phase() != null) AnimExpr.evalFloat(clip.phase(), context, 0f);
                } else if (spec instanceof AnimationControllerLayerSpec controller) {
                    for (AnimationControllerStateSpec state : controller.states()) {
                        check(clips.containsKey(state.animation()), modelName + ": controller state " + state.id() + " needs clip " + state.animation());
                    }
                    controller.transitions().forEach(t -> AnimExpr.evalBool(t.condition(), context, false));
                } else if (spec instanceof ProceduralLayerSpec procedural) {
                    for (ProceduralBoneTransformSpec transform : procedural.transforms()) {
                        if (transform.rotation() != null) AnimExpr.evalVector(transform.rotation(), context);
                        if (transform.translation() != null) AnimExpr.evalVector(transform.translation(), context);
                    }
                }
            }
            check(AnimExpr.warnedSources().isEmpty(), "expressions failed to compile: " + AnimExpr.warnedSources());

            for (int i = 0; i <= 36; i++) {
                float phase = i / 36f;
                double pitch = Math.toRadians(-90 + 180 * phase);
                compare(def, clips.get("bow_right"), "RightArm", phase, vanilla(-Math.PI / 2 + pitch, -0.1, 0), modelName + " bow_right");
                compare(def, clips.get("bow_right"), "LeftArm", phase, vanilla(-Math.PI / 2 + pitch, 0.5, 0), modelName + " bow_right");
                compare(def, clips.get("crossbow_hold_left"), "LeftArm", phase, vanilla(-Math.PI / 2 + pitch + 0.1, 0.3, 0), modelName + " crossbow_hold_left");
                compare(def, clips.get("crossbow_hold_left"), "RightArm", phase, vanilla(-1.5 + pitch, -0.6, 0), modelName + " crossbow_hold_left");
                compare(def, clips.get("spyglass_right"), "RightArm", phase,
                        vanilla(Math.max(-2.4, Math.min(3.3, pitch - 1.9198622)), -0.2617994, 0), modelName + " spyglass_right");
                compare(def, clips.get("horn_left"), "LeftArm", phase,
                        vanilla(Math.max(-1.2, Math.min(1.2, pitch)) - 1.4835298, Math.PI / 6, 0), modelName + " horn_left");
            }
            for (int i = 0; i <= 20; i++) {
                float f = i / 20f;
                compare(def, clips.get("crossbow_charge_right"), "LeftArm", f,
                        vanilla(-0.97079635 + (-Math.PI / 2 + 0.97079635) * f, 0.4 + 0.45 * f, 0), modelName + " crossbow_charge_right");
                double t = f;
                double bodyY = Math.sin(Math.sqrt(t) * Math.PI * 2) * 0.2;
                double ff = 1 - Math.pow(1 - t, 4);
                double ax = -(Math.sin(ff * Math.PI) * 1.2 + Math.sin(t * Math.PI) * 0.525);
                compare(def, clips.get("swing_right"), "Body", f, vanilla(0, bodyY, 0), modelName + " swing_right");
                compare(def, clips.get("swing_right"), "RightArm", f, vanilla(ax, bodyY * 2, Math.sin(t * Math.PI) * -0.4), modelName + " swing_right");
            }
            for (int i = 0; i <= 52; i++) {
                float phase = i / 52f;
                double f5 = phase * 26.0;
                double q = (-65 * f5 + f5 * f5) / (-65 * 14 + 14 * 14);
                Quaternionf right;
                if (f5 < 14) right = vanilla(0, Math.PI, Math.PI - 1.8707964 * q);
                else if (f5 < 22) {
                    double f6 = (f5 - 14) / 8;
                    right = vanilla(Math.PI / 2 * f6, Math.PI, 1.2707963 + 1.8707964 * f6);
                } else {
                    double f3 = (f5 - 22) / 4;
                    right = vanilla(Math.PI / 2 - Math.PI / 2 * f3, Math.PI, Math.PI);
                }
                compare(def, clips.get("swim"), "RightArm", phase, right, modelName + " swim");
            }
            compare(def, clips.get("block_left"), "LeftArm", 0.5f, vanilla(-0.9424779, Math.PI / 6, 0), modelName + " block_left");
            compare(def, clips.get("hold_item_right"), "RightArm", 0.5f, vanilla(-Math.PI / 10, 0, 0), modelName + " hold_item_right");

            for (String loco : new String[]{"loco_run", "loco_walk", "loco_air"}) {
                AnimationClip clip = clips.get(loco);
                check(clip != null, modelName + " missing " + loco);
                if (clip == null) continue;
                for (int i = 0; i <= 20; i++) {
                    float phase = i / 20f;
                    for (String bone : new String[]{"RightArm", "LeftArm"}) {
                        Quaternionf q = boneAt(def, clip, bone, phase);
                        double lift = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, -q.transform(new Vector3f(0, -1, 0)).y))));
                        check(lift <= 40, modelName + " " + loco + " " + bone + " raised " + lift + " deg at " + phase);
                    }
                    for (String bone : new String[]{"RightHand", "LeftHand"}) {
                        Quaternionf q = boneAt(def, clip, bone, phase);
                        double bend = Math.toDegrees(2 * Math.acos(Math.min(1.0, Math.abs(q.w))));
                        check(bend <= 45, modelName + " " + loco + " " + bone + " elbow " + bend + " deg at " + phase);
                    }
                }
            }
        }
        com.dimalab.storymodengine.common.model.ModelDefinition classic = model("player_model");
        Vector3f upper = new Vector3f(classic.nodeByName("RightHand").bindTranslation());
        Vector3f lower = new Vector3f(classic.nodeByName("RightHandItem").bindTranslation());
        float scale = 0.9375f;
        float reach = (upper.length() + lower.length()) * scale;
        com.mojang.blaze3d.vertex.PoseStack fistPose = new com.mojang.blaze3d.vertex.PoseStack();
        fistPose.translate(0.64000005f, -0.6f, -0.71999997f);
        fistPose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(45f));
        fistPose.translate(-1f, 3.6f, 3.5f);
        fistPose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(120f));
        fistPose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(200f));
        fistPose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-135f));
        fistPose.translate(5.6f, 0f, 0f);
        Vector3f fist = fistPose.last().pose().transformPosition(new Vector3f(-0.375f, 0.72f, 0f));
        Vector3f shoulderBase = fistPose.last().pose().transformPosition(new Vector3f(-0.3125f, 0.125f, 0f));
        System.out.println("vanilla bare fist (view) " + fist + ", vanilla shoulder end " + shoulderBase);
        Vector3f shoulder = new Vector3f(0.38f, -0.62f, -0.40f);
        Vector3f bareLocal = new Vector3f(fist).sub(shoulderBase).normalize().mul((upper.length() + lower.length()) * 0.97f);
        for (Vector3f local : new Vector3f[]{new Vector3f(0.56f, -0.52f, -0.72f).sub(shoulder).div(scale), bareLocal}) {
            check(local.length() * scale < reach, "rest target " + local + " out of reach");
            kotlin.Pair<Quaternionf, Quaternionf> ik = com.dimalab.storymodengine.client.playermodel.FirstPersonArms.INSTANCE.solve(upper, lower, local, new Vector3f(0.7f, -1f, 0.25f));
            Vector3f fk = new Vector3f(lower).rotate(ik.getSecond()).add(upper).rotate(ik.getFirst());
            check(fk.distance(local) < 0.002f, "IK should reach " + local + ", got " + fk);
            Vector3f elbow = new Vector3f(upper).rotate(ik.getFirst());
            float along = elbow.dot(new Vector3f(local).normalize());
            Vector3f onLine = new Vector3f(local).normalize().mul(along);
            check(elbow.y <= onLine.y + 0.005f, "elbow should bend downward from the shoulder-hand line, got " + elbow + " vs line " + onLine);
        }
        System.out.printf("worst third-person error %.3f deg%n", worst);
        System.out.println(failures == 0 ? "ALL " + checks + " ANIMLIB CHECKS PASSED" : failures + " / " + checks + " ANIMLIB CHECKS FAILED");
    }
}

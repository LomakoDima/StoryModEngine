import com.dimalab.storymodengine.api.model.LayerBlendMode;
import com.dimalab.storymodengine.client.model.AnimationPose;
import com.dimalab.storymodengine.client.model.BonePose;
import com.dimalab.storymodengine.client.model.ModelInstance;
import com.dimalab.storymodengine.client.model.RuntimeNode;
import com.dimalab.storymodengine.client.model.animator.AlsHumanoidPreset;
import com.dimalab.storymodengine.client.model.animator.AnimationControllerLayerSpec;
import com.dimalab.storymodengine.client.model.animator.AnimationControllerStateSpec;
import com.dimalab.storymodengine.client.model.animator.AnimatorLayerSpec;
import com.dimalab.storymodengine.client.model.animator.AnimatorPresets;
import com.dimalab.storymodengine.client.model.animator.BlendSpaceSampler;
import com.dimalab.storymodengine.client.model.animator.BlendSpaceSpec;
import com.dimalab.storymodengine.client.model.animator.ClipAnimationLayerSpec;
import com.dimalab.storymodengine.client.model.animator.DistanceMatching;
import com.dimalab.storymodengine.client.model.animator.Inertialization;
import com.dimalab.storymodengine.client.model.animator.ProceduralLayerSpec;
import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext;
import com.dimalab.storymodengine.client.model.animator.expr.AnimExpr;
import com.dimalab.storymodengine.client.model.ik.TwoBoneIk;
import com.dimalab.storymodengine.common.model.AnimationClip;
import com.dimalab.storymodengine.common.model.ModelDefinition;
import com.dimalab.storymodengine.common.model.ModelMetadata;
import com.dimalab.storymodengine.common.model.ModelMetadataLoader;
import com.dimalab.storymodengine.common.model.anim.AnimationLibrary;
import com.dimalab.storymodengine.common.model.gltf.GltfModelParser;
import com.dimalab.storymodengine.common.model.rig.HumanoidRoles;
import com.dimalab.storymodengine.common.movement.MantleGeometry;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class LocoCheck {

    static final Path RES = Path.of(System.getProperty("sme.root", "../..")).resolve("src/main/resources/assets/storymodengine/storymodengine");
    static final float SCALE = 0.9375f;
    static int checks = 0;
    static int failures = 0;

    static void check(boolean ok, String message) {
        checks++;
        if (!ok) {
            failures++;
            if (failures < 60) System.out.println("FAIL " + message);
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

    static double angle(Quaternionf a, Quaternionf b) {
        double dot = Math.abs(a.x * b.x + a.y * b.y + a.z * b.z + a.w * b.w);
        return Math.toDegrees(2 * Math.acos(Math.min(1.0, dot)));
    }

    public static void main(String[] args) throws Exception {
        AnimationLibrary vanilla = library("player_vanilla");
        AnimationLibrary locomotion = library("player_locomotion");
        System.out.println("library clips: vanilla " + vanilla.clips().size() + ", locomotion " + locomotion.clips().size());

        AnimationControllerLayerSpec als = null;
        for (AnimatorLayerSpec spec : AnimatorPresets.get(AlsHumanoidPreset.ID)) {
            if (spec.id().equals(AlsHumanoidPreset.LAYER)) als = (AnimationControllerLayerSpec) spec;
        }
        check(als != null, "ALS preset has the locomotion controller");

        blendWeights(als);
        for (String modelName : new String[]{"player_model", "player_model_slim"}) {
            ModelDefinition def = model(modelName);
            Map<String, AnimationClip> clips = clipsOf(def, vanilla, locomotion);
            presetResolves(modelName, def, clips);
            roles(modelName, def);
        }
        ModelDefinition slim = model("player_model_slim");
        Map<String, AnimationClip> clips = clipsOf(slim, vanilla, locomotion);
        markers(als, clips);
        footSlide(slim, clips);
        distanceMatching(clips);
        ikRegression();
        ikChain(slim);
        inertialization();
        mantlePaths();
        strafeSeparation(slim, clips);
        mantleFeet(slim, clips);
        softIk();

        System.out.println("checks " + checks + ", failures " + failures);
        System.out.println(failures == 0 ? "LOCO OK" : "LOCO FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }

    static Map<String, AnimationClip> clipsOf(ModelDefinition def, AnimationLibrary... libraries) {
        Map<String, AnimationClip> clips = new LinkedHashMap<>();
        for (AnimationClip clip : def.animations()) clips.put(clip.name(), clip);
        for (AnimationLibrary lib : libraries) {
            for (AnimationLibrary.Clip clip : lib.clips().values()) {
                for (String bone : clip.bones().keySet()) {
                    check(def.nodeByName(bone) != null, def.id() + ": " + clip.name() + " targets missing bone " + bone);
                }
                clips.putIfAbsent(clip.name(), AnimationLibrary.bake(clip, def));
            }
        }
        return clips;
    }

    static void blendWeights(AnimationControllerLayerSpec als) {
        for (AnimationControllerStateSpec state : als.states()) {
            BlendSpaceSpec space = state.blendSpace();
            if (space == null) continue;
            for (float angle = -180f; angle <= 180f; angle += 7.5f) {
                for (float speed = 0f; speed <= 7f; speed += 0.37f) {
                    List<BlendSpaceSampler.Weighted> weights = BlendSpaceSampler.weights(space, angle, speed);
                    float sum = 0f;
                    boolean positive = true;
                    for (BlendSpaceSampler.Weighted w : weights) {
                        sum += w.weight();
                        positive &= w.weight() >= 0f;
                    }
                    check(Math.abs(sum - 1f) < 1e-4f && positive, String.format("%s weights at %.1f/%.2f sum %.5f", state.id(), angle, speed, sum));
                }
            }
            List<BlendSpaceSampler.Weighted> forward = BlendSpaceSampler.weights(space, 0f, 4.32f);
            check(forward.size() == 1 && forward.get(0).sample().animation().endsWith("_f") || state.id().equals("crouch_moving"),
                    state.id() + ": forward at run speed should be a single forward clip");
            List<BlendSpaceSampler.Weighted> back = BlendSpaceSampler.weights(space, -180f, 2.16f);
            check(back.stream().anyMatch(w -> w.sample().animation().endsWith("_b") && w.weight() > 0.99f),
                    state.id() + ": -180 must resolve to the backward clip through the wrap");
        }
    }

    static void presetResolves(String modelName, ModelDefinition def, Map<String, AnimationClip> clips) {
        check(def.metadata().animationController().equals(AlsHumanoidPreset.ID), modelName + " uses the ALS preset");
        check(def.metadata().animationLibraries().size() == 2, modelName + " lists the vanilla and locomotion libraries");
        AnimEvalContext context = new AnimEvalContext();
        for (AnimatorLayerSpec spec : AnimatorPresets.get(AlsHumanoidPreset.ID)) {
            AnimExpr.evalFloat(spec.weight(), context, 0f);
            if (spec instanceof ClipAnimationLayerSpec clip) {
                check(clips.containsKey(clip.animation()), modelName + ": layer " + clip.id() + " needs clip " + clip.animation());
                if (clip.phase() != null) AnimExpr.evalFloat(clip.phase(), context, 0f);
            } else if (spec instanceof AnimationControllerLayerSpec controller) {
                for (AnimationControllerStateSpec state : controller.states()) {
                    if (state.blendSpace() != null) {
                        for (BlendSpaceSpec.Sample sample : state.blendSpace().samples()) {
                            check(clips.containsKey(sample.animation()), modelName + ": blend space " + state.id() + " needs " + sample.animation());
                        }
                        AnimExpr.evalFloat(state.blendSpace().x(), context, 0f);
                    } else {
                        check(clips.containsKey(state.animation()), modelName + ": state " + state.id() + " needs clip " + state.animation());
                    }
                    if (state.phase() != null) AnimExpr.evalFloat(state.phase(), context, 0f);
                    if (state.distanceMatch() != null) {
                        AnimExpr.evalFloat(state.distanceMatch().value(), context, 0f);
                        AnimationClip clip = clips.get(state.animation());
                        check(clip != null && clip.meta().curves().containsKey(state.distanceMatch().curve()),
                                modelName + ": " + state.id() + " needs a " + state.distanceMatch().curve() + " curve");
                    }
                }
                List<String> ids = new ArrayList<>();
                controller.states().forEach(s -> ids.add(s.id()));
                controller.transitions().forEach(t -> {
                    AnimExpr.evalBool(t.condition(), context, false);
                    AnimExpr.evalFloat(t.duration(), context, 0f);
                    check(t.from().equals("__any__") || ids.contains(t.from()), "transition from unknown state " + t.from());
                    check(ids.contains(t.to()), "transition to unknown state " + t.to());
                });
            } else if (spec instanceof ProceduralLayerSpec procedural) {
                check(procedural.transforms() != null, "procedural layer " + procedural.id());
            }
        }
    }

    static void roles(String modelName, ModelDefinition def) {
        HumanoidRoles roles = def.metadata().humanoid();
        check(roles != null && "storymodengine:als".equals(roles.profile()), modelName + " declares the ALS humanoid profile");
        if (roles == null) return;
        for (String bone : new String[]{roles.pelvis(), roles.spine(), roles.chest(), roles.head(),
                roles.leftLeg().upper(), roles.leftLeg().lower(), roles.rightLeg().upper(), roles.rightLeg().lower(),
                roles.leftArm().upper(), roles.leftArm().lower(), roles.leftArm().effectorNode(),
                roles.rightArm().upper(), roles.rightArm().lower(), roles.rightArm().effectorNode()}) {
            check(bone != null && def.nodeByName(bone) != null, modelName + ": role bone " + bone);
        }
    }

    static void markers(AnimationControllerLayerSpec als, Map<String, AnimationClip> clips) {
        for (AnimationControllerStateSpec state : als.states()) {
            if (state.blendSpace() == null) continue;
            for (BlendSpaceSpec.Sample sample : state.blendSpace().samples()) {
                AnimationClip clip = clips.get(sample.animation());
                if (clip == null) continue;
                check(clip.meta().speed() > 0f, sample.animation() + " has a nominal speed");
                check(Math.abs(clip.meta().marker("footL_down", -1f)) < 1e-4f, sample.animation() + " left foot down at 0");
                check(Math.abs(clip.meta().marker("footR_down", -1f) - 0.5f) < 1e-4f, sample.animation() + " right foot down at 0.5");
                check(Math.abs(clip.meta().speed() - sample.y()) < 0.05f || state.id().equals("crouch_moving"),
                        sample.animation() + " speed matches its blend-space row");
            }
        }
    }

    static Vector3f sole(ModelInstance instance, String lower) {
        RuntimeNode node = instance.nodesByName().get(lower);
        return node.globalMatrix().transformPosition(new Vector3f(0f, -0.375f, 0f));
    }

    static void pose(ModelInstance instance, AnimationClip clip, float time) {
        for (RuntimeNode root : instance.roots()) root.resetPoseRecursive();
        AnimationPose.sample(clip, time, null).applyTo(instance.nodesByIndex(), LayerBlendMode.OVERRIDE, 1f);
        instance.updateHierarchy();
    }

    static void footSlide(ModelDefinition def, Map<String, AnimationClip> clips) {
        ModelInstance instance = new ModelInstance(def);
        Map<String, float[]> directions = Map.of("f", new float[]{0f, -1f}, "b", new float[]{0f, 1f},
                "l", new float[]{-1f, 0f}, "r", new float[]{1f, 0f});
        double worst = 0;
        for (Map.Entry<String, AnimationClip> entry : clips.entrySet()) {
            String name = entry.getKey();
            if (!name.matches("(walk|run|sprint|crouch_walk)_[fblr]")) continue;
            AnimationClip clip = entry.getValue();
            float[] dir = directions.get(name.substring(name.length() - 1));
            float speed = clip.meta().speed();
            check(clip.loop(), name + " is marked looping");
            for (String[] foot : new String[][]{{"LeftStep", "footLockL"}, {"RightStep", "footLockR"}}) {
                List<Vector3f> window = new ArrayList<>();
                int steps = 240;
                for (int i = 0; i <= steps; i++) {
                    float t = clip.duration() * i / steps;
                    float lock = clip.meta().curve(foot[1], t, 0f);
                    if (lock < 0.5f) {
                        worst = Math.max(worst, closeWindow(window, name + " " + foot[0]));
                        continue;
                    }
                    pose(instance, clip, t);
                    Vector3f s = sole(instance, foot[0]);
                    float travelled = speed * t / SCALE;
                    window.add(new Vector3f(s.x + dir[0] * travelled, s.y, s.z + dir[1] * travelled));
                }
                worst = Math.max(worst, closeWindow(window, name + " " + foot[0]));
            }
        }
        System.out.printf("worst planted-foot slide (java FK): %.4f model units%n", worst);
    }

    static double closeWindow(List<Vector3f> window, String label) {
        if (window.size() < 3) {
            window.clear();
            return 0;
        }
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minZ = Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        for (Vector3f v : window) {
            minX = Math.min(minX, v.x);
            maxX = Math.max(maxX, v.x);
            minZ = Math.min(minZ, v.z);
            maxZ = Math.max(maxZ, v.z);
        }
        double slide = Math.hypot(maxX - minX, maxZ - minZ);
        check(slide < 0.01, String.format("%s slides %.4f during lock", label, slide));
        window.clear();
        return slide;
    }

    static void distanceMatching(Map<String, AnimationClip> clips) {
        for (String name : new String[]{"start_walk", "start_run", "stop_walk_l", "stop_walk_r", "stop_run_l", "stop_run_r"}) {
            AnimationClip clip = clips.get(name);
            check(clip != null, name + " exists");
            if (clip == null) continue;
            boolean stop = name.startsWith("stop");
            float plant = stop ? DistanceMatching.timeFor(clip, "distance", 0f) : clip.duration();
            for (int i = 1; i < 40; i++) {
                float t = plant * i / 40f;
                float value = clip.meta().curve("distance", t, -1f);
                float matched = DistanceMatching.timeFor(clip, "distance", value);
                float back = clip.meta().curve("distance", matched, -1f);
                check(Math.abs(back - value) < 0.01f, String.format("%s distance round trip at %.3f: %.4f vs %.4f", name, t, back, value));
            }
            check(DistanceMatching.timeFor(clip, "distance", 99f) < 0f, name + " out-of-range distance returns -1");
        }
    }

    static void ikRegression() {
        Random random = new Random(7);
        double worst = 0;
        for (int i = 0; i < 2000; i++) {
            Vector3f upper = new Vector3f(rand(random), -0.25f - random.nextFloat() * 0.2f, rand(random) * 0.2f);
            Vector3f lower = new Vector3f(rand(random) * 0.1f, -0.28f, rand(random) * 0.1f);
            Vector3f target = new Vector3f(rand(random), rand(random), rand(random));
            Vector3f pole = new Vector3f(rand(random), -1f, rand(random));
            Quaternionf a1 = new Quaternionf();
            Quaternionf b1 = new Quaternionf();
            TwoBoneIk.solveLocal(upper, lower, target, pole, a1, b1);
            Quaternionf[] reference = referenceSolve(upper, lower, target, pole);
            worst = Math.max(worst, Math.max(difference(a1, reference[0]), difference(b1, reference[1])));
        }
        check(worst < 1e-5, String.format("TwoBoneIk.solveLocal differs from the FirstPersonArms formula by %.7f", worst));
    }

    static double difference(Quaternionf a, Quaternionf b) {
        double same = Math.max(Math.max(Math.abs(a.x - b.x), Math.abs(a.y - b.y)), Math.max(Math.abs(a.z - b.z), Math.abs(a.w - b.w)));
        double flipped = Math.max(Math.max(Math.abs(a.x + b.x), Math.abs(a.y + b.y)), Math.max(Math.abs(a.z + b.z), Math.abs(a.w + b.w)));
        return Math.min(same, flipped);
    }

    static float rand(Random random) {
        return random.nextFloat() * 2f - 1f;
    }

    static Quaternionf[] referenceSolve(Vector3f upper, Vector3f lower, Vector3f target, Vector3f pole) {
        float a = upper.length();
        float b = lower.length();
        float distance = Math.max(Math.abs(a - b) + 1e-4f, Math.min(a + b - 1e-4f, target.length()));
        Vector3f u = new Vector3f(target).normalize();
        Vector3f v = new Vector3f(pole).sub(new Vector3f(u).mul(pole.dot(u)));
        if (v.lengthSquared() < 1e-8f) v.set(0f, -1f, 0f);
        v.normalize();
        float cosA = Math.max(-1f, Math.min(1f, (a * a + distance * distance - b * b) / (2f * a * distance)));
        float angle = (float) Math.acos(cosA);
        Vector3f elbow = new Vector3f(u).mul(a * (float) Math.cos(angle)).add(new Vector3f(v).mul(a * (float) Math.sin(angle)));
        Vector3f reach = new Vector3f(u).mul(distance);
        Quaternionf arm = new Quaternionf().rotationTo(new Vector3f(upper).normalize(), new Vector3f(elbow).normalize());
        Vector3f current = arm.transform(new Vector3f(lower).normalize());
        Vector3f wanted = new Vector3f(reach).sub(elbow).normalize();
        Quaternionf world = new Quaternionf().rotationTo(current, wanted);
        Quaternionf local = new Quaternionf(arm).conjugate().mul(world).mul(arm);
        return new Quaternionf[]{arm, local};
    }

    static void ikChain(ModelDefinition def) {
        ModelInstance instance = new ModelInstance(def);
        Random random = new Random(11);
        double worst = 0;
        int bentForward = 0;
        int trials = 400;
        for (int i = 0; i < trials; i++) {
            for (RuntimeNode root : instance.roots()) root.resetPoseRecursive();
            instance.updateHierarchy();
            RuntimeNode hip = instance.nodesByName().get("LeftLeg");
            RuntimeNode knee = instance.nodesByName().get("LeftStep");
            Vector3f hipPos = hip.globalMatrix().getTranslation(new Vector3f());
            Vector3f target = new Vector3f(hipPos.x + rand(random) * 0.15f, hipPos.y - 0.45f - random.nextFloat() * 0.2f,
                    hipPos.z + rand(random) * 0.35f);
            boolean solved = TwoBoneIk.solveChain(hip, knee, new Vector3f(0f, -0.375f, 0f), target, new Vector3f(0f, 0f, -1f), 1f);
            check(solved, "solveChain ran");
            instance.updateHierarchy();
            Vector3f reached = sole(instance, "LeftStep");
            worst = Math.max(worst, reached.distance(target));
            Vector3f kneePos = knee.globalMatrix().getTranslation(new Vector3f());
            Vector3f line = new Vector3f(target).sub(hipPos).normalize();
            Vector3f offset = new Vector3f(kneePos).sub(hipPos);
            offset.sub(new Vector3f(line).mul(offset.dot(line)));
            if (offset.z <= 1e-4f) bentForward++;
        }
        check(worst < 1e-3, String.format("solveChain reach error %.5f", worst));
        check(bentForward == trials, "knee bends forward in " + bentForward + "/" + trials);
    }

    static void inertialization() {
        AnimationPose source = new AnimationPose();
        BonePose bone = source.bone(1);
        bone.rotation = new Quaternionf().rotationX((float) Math.toRadians(60));
        bone.translation = new Vector3f(0.2f, 0f, 0f);
        AnimationPose target = new AnimationPose();
        target.bone(1).rotation = new Quaternionf();
        target.bone(1).translation = new Vector3f();
        Inertialization inertia = new Inertialization(source, null, 0f, 0.3f);
        float dt = 1f / 60f;
        AnimationPose first = inertia.apply(target, dt);
        check(angle(first.get(1).rotation, source.get(1).rotation) < 0.01, "inertialization starts at the source pose");
        check(first.get(1).translation.distance(source.get(1).translation) < 1e-4f, "inertialization starts at the source translation");
        double previous = 60;
        boolean monotonic = true;
        for (int i = 0; i < 30 && !inertia.finished(); i++) {
            AnimationPose out = inertia.apply(target, dt);
            double now = angle(out.get(1).rotation, new Quaternionf());
            monotonic &= now <= previous + 1e-3;
            previous = now;
        }
        check(monotonic, "inertialized offset decays without overshoot");
        check(inertia.finished(), "inertialization finishes within its duration");
        AnimationPose last = inertia.apply(target, dt);
        check(angle(last.get(1).rotation, new Quaternionf()) < 1e-3, "inertialization ends on the target");
    }

    static Vector3f lowestCorner(ModelInstance instance, String lower) {
        RuntimeNode node = instance.nodesByName().get(lower);
        Vector3f best = null;
        for (float x : new float[]{-0.125f, 0.125f}) {
            for (float z : new float[]{-0.125f, 0.125f}) {
                Vector3f corner = node.globalMatrix().transformPosition(new Vector3f(x, -0.375f, z));
                if (best == null || corner.y < best.y) best = corner;
            }
        }
        return best;
    }

    static void strafeSeparation(ModelDefinition def, Map<String, AnimationClip> clips) {
        ModelInstance instance = new ModelInstance(def);
        double worst = 9;
        for (Map.Entry<String, AnimationClip> entry : clips.entrySet()) {
            String name = entry.getKey();
            if (!name.matches("(walk|run|sprint|crouch_walk)_[fblr]")) continue;
            boolean lateral = name.endsWith("_l") || name.endsWith("_r");
            AnimationClip clip = entry.getValue();
            double clipWorst = 9;
            for (int i = 0; i <= 120; i++) {
                pose(instance, clip, clip.duration() * i / 120f);
                Vector3f left = sole(instance, "LeftStep");
                Vector3f right = sole(instance, "RightStep");
                double across = lateral ? Math.abs(right.z - left.z) : Math.abs(right.x - left.x);
                clipWorst = Math.min(clipWorst, across);
            }
            check(clipWorst >= 0.15, String.format("%s feet come within %.3f across the motion (crossing)", name, clipWorst));
            worst = Math.min(worst, clipWorst);
        }
        System.out.printf("closest feet across motion: %.3f model units%n", worst);
    }

    static void mantleFeet(ModelDefinition def, Map<String, AnimationClip> clips) {
        ModelInstance instance = new ModelInstance(def);
        Object[][] cases = {{"mantle_low", MantleGeometry.LOW, 1.0}, {"mantle_mid", MantleGeometry.HIGH, 1.5}, {"mantle_high", MantleGeometry.HIGH, 2.0}};
        for (Object[] c : cases) {
            String name = (String) c[0];
            AnimationClip clip = clips.get(name);
            check(clip != null, name + " exists");
            if (clip == null) continue;
            double height = (Double) c[2];
            MantleGeometry.Plan plan = new MantleGeometry.Plan((Integer) c[1], new Vec3(0, 0, 0), height, new Vec3(0, height, 1.0),
                    new Vec3(0, height, 0.35), 0f);
            check(Math.abs(clip.meta().curve("footLedgeL", clip.duration(), 0f) - 1f) < 1e-3
                    && Math.abs(clip.meta().curve("footLedgeR", clip.duration(), 0f) - 1f) < 1e-3, name + ": both feet end on the ledge");
            for (String[] foot : new String[][]{{"LeftStep", "footLockL", "footLedgeL"}, {"RightStep", "footLockR", "footLedgeR"}}) {
                List<Vector3f> window = new ArrayList<>();
                for (int i = 0; i <= 200; i++) {
                    float t = clip.duration() * i / 200f;
                    float lock = clip.meta().curve(foot[1], t, 0f);
                    if (lock <= 0.5f) {
                        closeWindow(window, name + " " + foot[0]);
                        continue;
                    }
                    pose(instance, clip, t);
                    Vec3 body = MantleGeometry.at(plan, t / clip.duration());
                    Vector3f corner = lowestCorner(instance, foot[0]);
                    double up = body.y + corner.y * SCALE;
                    double forward = body.z - sole(instance, foot[0]).z * SCALE;
                    boolean ledge = clip.meta().curve(foot[2], t, 0f) > 0.5f;
                    double support = ledge ? height : 0.0;
                    check(Math.abs(up - support) < 0.03, String.format("%s %s at %.4f stands at %.3f, support %.2f lock %.3f ledge %.3f", name, foot[0], t, up, support, lock, clip.meta().curve(foot[2], t, 0f)));
                    if (ledge) check(forward > 0.35 + 0.04, String.format("%s %s on the ledge at %.3f forward is past the edge", name, foot[0], forward));
                    window.add(new Vector3f((float) (sole(instance, foot[0]).x * SCALE), (float) up, (float) forward));
                }
                closeWindow(window, name + " " + foot[0]);
            }
        }
    }

    static void softIk() {
        float length = 0.75f;
        float softness = 0.035f;
        float previous = 0f;
        boolean monotonic = true;
        for (int i = 0; i <= 400; i++) {
            float d = length * 1.2f * i / 400f;
            float soft = TwoBoneIk.soften(d, length, softness);
            monotonic &= soft >= previous - 1e-6f;
            check(soft <= length + 1e-6f, "soft distance stays within the leg length");
            if (d <= length - softness) check(Math.abs(soft - d) < 1e-6f, "soft IK leaves short distances untouched");
            previous = soft;
        }
        check(monotonic, "soft IK distance is monotonic");
    }

    static void mantlePaths() {
        for (int type : new int[]{MantleGeometry.LOW, MantleGeometry.HIGH, MantleGeometry.VAULT}) {
            Vec3 start = new Vec3(10.5, 64, 10.5);
            double top = type == MantleGeometry.HIGH ? 66 : 65;
            Vec3 target = type == MantleGeometry.VAULT ? new Vec3(10.5, 64, 12.5) : new Vec3(10.5, top, 11.4);
            MantleGeometry.Plan plan = new MantleGeometry.Plan(type, start, top, target, new Vec3(10.5, top, 10.85), 0f);
            check(MantleGeometry.at(plan, 0f).distanceTo(start) < 1e-6, type + ": path starts at the start");
            check(MantleGeometry.at(plan, 1f).distanceTo(target) < 0.03, type + ": path ends at the target");
            Vec3 previous = start;
            boolean riseFirst = true;
            for (int i = 1; i <= 100; i++) {
                Vec3 point = MantleGeometry.at(plan, i / 100f);
                if (point.y < top - 0.01 && type != MantleGeometry.VAULT) {
                    riseFirst &= Math.abs(point.x - start.x) < 1e-9 && Math.abs(point.z - start.z) < 1e-9;
                }
                check(point.distanceTo(previous) < 0.2, type + ": path has no jumps");
                previous = point;
            }
            check(riseFirst, type + ": the body rises along the wall before moving over the ledge");
            check(plan.ticks() > 0, type + ": duration");
        }
    }
}

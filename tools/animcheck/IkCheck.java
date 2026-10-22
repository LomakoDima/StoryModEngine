import com.dimalab.storymodengine.client.model.ModelInstance;
import com.dimalab.storymodengine.client.model.RenderFrameClock;
import com.dimalab.storymodengine.client.model.RuntimeNode;
import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext;
import com.dimalab.storymodengine.client.model.locomotion.GroundSampler;
import com.dimalab.storymodengine.client.model.locomotion.LocomotionState;
import com.dimalab.storymodengine.common.model.AnimationClip;
import com.dimalab.storymodengine.common.model.ModelDefinition;
import com.dimalab.storymodengine.common.model.ModelMetadata;
import com.dimalab.storymodengine.common.model.ModelMetadataLoader;
import com.dimalab.storymodengine.common.model.anim.AnimationLibrary;
import com.dimalab.storymodengine.common.model.gltf.GltfModelParser;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class IkCheck {

    static final Path RES = Path.of(System.getProperty("sme.root", "../..")).resolve("src/main/resources/assets/storymodengine/storymodengine");
    static final float SCALE = 0.9375f;
    static final float DT = 1f / 60f;
    static final double FOOT_HALF = 0.125 * 0.9375;
    static int checks = 0;
    static int failures = 0;
    static long frame = 1000;
    static String DEBUG;

    interface Terrain {
        double height(double x, double z);
    }

    interface Speed {
        float at(float t);
    }

    record Scenario(String name, float seconds, Speed speed, float direction, Terrain terrain, double startX, double startZ,
                    float jitterLimit, boolean groundStrict) {
    }

    record Result(double kneeJerk, double thighJerk, double hang, double sink, double slide, int stanceSamples) {
    }

    static void check(boolean ok, String message) {
        checks++;
        if (!ok) {
            failures++;
            if (failures < 60) System.out.println("FAIL " + message);
        }
    }

    static ModelDefinition model() throws Exception {
        String name = "player_model_slim";
        byte[] bytes = Files.readAllBytes(RES.resolve("models/" + name + ".gltf"));
        byte[] meta = Files.readAllBytes(RES.resolve("models/" + name + ".gltf.smemeta"));
        ResourceLocation id = new ResourceLocation("storymodengine", "storymodengine/models/" + name + ".gltf");
        ModelMetadata metadata = ModelMetadataLoader.parse(id, meta);
        ModelDefinition def = GltfModelParser.parse(id, bytes, null, metadata);
        List<AnimationClip> clips = new ArrayList<>(def.animations());
        Set<String> names = new HashSet<>();
        clips.forEach(c -> names.add(c.name()));
        for (String libraryName : new String[]{"player_vanilla", "player_locomotion"}) {
            String json = Files.readString(RES.resolve("animations/" + libraryName + ".smeanim"));
            AnimationLibrary library = AnimationLibrary.parse(new ResourceLocation("storymodengine", libraryName),
                    JsonParser.parseString(json).getAsJsonObject());
            for (AnimationLibrary.Clip clip : library.clips().values()) {
                if (names.add(clip.name())) clips.add(AnimationLibrary.bake(clip, def));
            }
        }
        return new ModelDefinition(def.id(), def.roots(), clips, def.metadata());
    }

    static float mcAccel(float target, float t) {
        int ticks = (int) (t * 20f);
        float v = 0f;
        for (int i = 0; i < ticks; i++) v = v * 0.546f + target * (1f - 0.546f);
        return v;
    }

    public static void main(String[] args) throws Exception {
        DEBUG = args.length > 0 ? args[0] : null;
        ModelDefinition def = model();
        Terrain flat = (x, z) -> 0.0;
        Terrain stairs = (x, z) -> z < 2.0 ? 0.0 : Math.min(2.0, Math.floor((z - 2.0) / 0.5 + 1.0) * 0.5);
        Terrain terrace = (x, z) -> z < 2.0 ? 0.0 : Math.min(2.0, Math.floor((z - 2.0) / 1.0 + 1.0) * 0.5);
        Terrain edge = (x, z) -> x < -0.02 ? -1.0 : 0.0;
        Terrain slab = (x, z) -> x < 0.0 ? 0.5 : 0.0;
        List<Scenario> scenarios = List.of(
                new Scenario("idle", 3f, t -> 0f, 0f, flat, 0.5, 0.5, 0.6f, true),
                new Scenario("walk_f", 4f, t -> 2.16f, 0f, flat, 0.5, 0.5, 2.5f, true),
                new Scenario("run_f", 4f, t -> 4.32f, 0f, flat, 0.5, 0.5, 4f, true),
                new Scenario("run_r", 4f, t -> 4.32f, 90f, flat, 0.5, 0.5, 4f, true),
                new Scenario("run_b", 4f, t -> 4.32f, 180f, flat, 0.5, 0.5, 4f, true),
                new Scenario("walk_stairs", 4f, t -> 2.16f, 0f, stairs, 0.5, 0.3, 55f, false),
                new Scenario("walk_terrace", 4f, t -> 2.16f, 0f, terrace, 0.5, 0.3, 30f, false),
                new Scenario("stand_slab", 2f, t -> 0f, 0f, slab, 0.0, 0.5, 0.6f, true),
                new Scenario("stand_edge", 2f, t -> 0f, 0f, edge, 0.0, 0.5, 0.6f, false),
                new Scenario("start_stop", 3f, t -> t < 1.5f ? mcAccel(4.32f, t) : mcAccel(4.32f, 1.5f) * (float) Math.pow(0.546, (t - 1.5f) * 20f),
                        0f, flat, 0.5, 0.5, 5f, true));

        System.out.printf("%-12s %8s %8s | %8s %8s | %7s %7s %7s%n", "scenario", "kneeJerk", "(no IK)", "thighJk", "(no IK)", "hang", "sink", "slide");
        for (Scenario scenario : scenarios) {
            Result off = run(def, scenario, false);
            Result on = run(def, scenario, true);
            System.out.printf("%-12s %8.3f %8.3f | %8.3f %8.3f | %7.3f %7.3f %7.3f%n", scenario.name(),
                    on.kneeJerk(), off.kneeJerk(), on.thighJerk(), off.thighJerk(), on.hang(), on.sink(), on.slide());
            check(on.kneeJerk() <= Math.max(scenario.jitterLimit(), off.kneeJerk() * 1.5),
                    String.format("%s: IK knee jerk %.3f deg/frame^2 (animation alone %.3f)", scenario.name(), on.kneeJerk(), off.kneeJerk()));
            check(on.thighJerk() <= Math.max(scenario.jitterLimit(), off.thighJerk() * 1.5),
                    String.format("%s: IK thigh jerk %.3f deg/frame^2 (animation alone %.3f)", scenario.name(), on.thighJerk(), off.thighJerk()));
            if (scenario.groundStrict()) {
                check(on.hang() < 0.03, String.format("%s: planted foot hangs %.3f above its support", scenario.name(), on.hang()));
                check(on.sink() < 0.03, String.format("%s: planted foot sinks %.3f into its support", scenario.name(), on.sink()));
            }
            check(on.slide() < 0.03, String.format("%s: planted foot slides %.3f", scenario.name(), on.slide()));
        }
        System.out.println("checks " + checks + ", failures " + failures);
        System.out.println(failures == 0 ? "IK OK" : "IK FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }

    static Result run(ModelDefinition def, Scenario scenario, boolean ik) {
        ModelInstance instance = new ModelInstance(def);
        LocomotionState state = instance.locomotion();
        AnimEvalContext context = instance.animContext();
        context.variables.put("respawn_progress", 1f);
        context.variables.put("is_alive", 1f);
        context.variables.put("is_player", 1f);
        context.variables.put("is_on_ground", 1f);
        GroundSampler sampler = (x, z, from, to) -> {
            double h = scenario.terrain().height(x, z);
            return h <= from && h >= to ? h : Double.NaN;
        };
        double x = scenario.startX();
        double z = scenario.startZ();
        double travelled = 0;
        double bodyY = 0;
        float yaw = 0f;
        double vRad = Math.toRadians(yaw + scenario.direction());
        double dirX = -Math.sin(vRad);
        double dirZ = Math.cos(vRad);
        float card = Math.round(scenario.direction() / 90f) * 90f;
        if (card <= -180f) card = 180f;

        RuntimeNode[] lowers = {instance.nodesByName().get("LeftStep"), instance.nodesByName().get("RightStep")};
        RuntimeNode[] uppers = {instance.nodesByName().get("LeftLeg"), instance.nodesByName().get("RightLeg")};
        String[] lockCurves = {"footLockL", "footLockR"};
        double[][] knee = new double[2][3];
        Vector3f[][] thigh = new Vector3f[2][3];
        double kneeJerk = 0, thighJerk = 0, hang = 0, sink = 0, slide = 0;
        double[][] lockStart = new double[2][];
        int stance = 0;
        int steps = Math.round(scenario.seconds() / DT);
        boolean wasMoving = false;
        for (int i = 0; i < steps; i++) {
            float t = i * DT;
            float speed = scenario.speed().at(t);
            x += dirX * speed * DT;
            z += dirZ * speed * DT;
            travelled += speed * DT;
            double support = Math.max(scenario.terrain().height(x, z + 0.3 * Math.signum(dirZ == 0 ? 1 : dirZ)),
                    scenario.terrain().height(x, z));
            if (i == 0) bodyY = support;
            bodyY = support > bodyY ? Math.min(support, bodyY + 0.5 / 3.0) : support;
            double y = bodyY;

            state.ready = true;
            state.enabled = true;
            state.weight = 1f;
            state.suspended = false;
            state.footIk = ik;
            state.ground = sampler;
            state.renderScale = SCALE;
            state.distanceToCamera = 0f;
            state.posX = x;
            state.posY = y;
            state.posZ = z;
            state.modelToLocal.identity().rotateY((float) Math.toRadians(180f - yaw)).scale(SCALE);
            state.localToModel.set(state.modelToLocal).invert(new Matrix4f());
            state.localToModel.set(new Matrix4f(state.modelToLocal).invert());
            state.speed = speed;
            boolean moving = wasMoving ? speed > 0.25f : speed > 0.6f;
            if (moving && !wasMoving) state.startDistance = 0f;
            if (moving) state.startDistance += speed * DT;
            wasMoving = moving;
            state.moving = moving;
            state.hasInput = scenario.name().equals("start_stop") ? t < 1.5f : moving;
            state.stopDistance = state.hasInput ? 0f : speed / 20f * 0.546f / (1f - 0.546f);
            state.direction = scenario.direction();
            state.cardinal = card;
            state.cardinalBlend = card;
            state.warpAngle = scenario.direction() - card;
            state.gait = speed < 3f ? 0 : 1;
            state.inAir = false;
            state.turnPhase = -1f;
            state.mantlePhase = -1f;
            state.landPhase = 1f;

            RenderFrameClock.set(frame++);
            instance.advance(DT);
            if (DEBUG != null && DEBUG.equals(scenario.name() + (ik ? "+" : "-")) && (i % 15 == 0 || (scenario.name().contains("stairs") && i > 30 && i < 150))) {
                var layer = (com.dimalab.storymodengine.client.model.animator.ControllerLayer) instance.animator().layer("als:locomotion");
                Vector3f model = instance.nodesByName().get("Model").translation();
                Vector3f c0 = lowestCorner(lowers[0]);
                Vector3f c1 = lowestCorner(lowers[1]);
                Vector3f k0 = lowers[0].globalMatrix().getTranslation(new Vector3f());
                Vector3f k1 = lowers[1].globalMatrix().getTranslation(new Vector3f());
                System.out.printf("t=%.2f z=%.2f y=%.2f state=%s modelY=%.3f kneeL=%.1f kneeR=%.1f cornerL=%.3f cornerR=%.3f kneeLz=%.3f kneeRz=%.3f tL=(%.2f,%.2f) tR=(%.2f,%.2f) lock=%s/%s%n", t, z, y,
                        layer.controller().stateId(), model.y,
                        Math.toDegrees(2 * Math.acos(Math.min(1.0, Math.abs(lowers[0].rotation().w)))),
                        Math.toDegrees(2 * Math.acos(Math.min(1.0, Math.abs(lowers[1].rotation().w)))), c0.y, c1.y, k0.z, k1.z,
                        state.footTargets[0].y, state.footTargets[0].z, state.footTargets[1].y, state.footTargets[1].z,
                        context.curves.get("footLockL"), context.curves.get("footLockR"));
            }

            for (int leg = 0; leg < 2; leg++) {
                double angle = Math.toDegrees(2 * Math.acos(Math.min(1.0, Math.abs(lowers[leg].rotation().w))));
                knee[leg][0] = knee[leg][1];
                knee[leg][1] = knee[leg][2];
                knee[leg][2] = angle;
                Vector3f hip = uppers[leg].globalMatrix().getTranslation(new Vector3f());
                Vector3f kneePos = lowers[leg].globalMatrix().getTranslation(new Vector3f());
                thigh[leg][0] = thigh[leg][1];
                thigh[leg][1] = thigh[leg][2];
                thigh[leg][2] = kneePos.sub(hip).normalize();
                if (i > 30 && i > 3) {
                    double kj = Math.abs(knee[leg][2] - 2 * knee[leg][1] + knee[leg][0]);
                    if (DEBUG != null && DEBUG.equals(scenario.name() + (ik ? "+" : "-")) && kj > 40) {
                        System.out.printf("KNEE t=%.3f leg=%d jerk=%.1f knees=%.1f/%.1f/%.1f y=%.3f near=? target=(%.3f,%.3f) locked=%s%n", t, leg, kj,
                                knee[leg][0], knee[leg][1], knee[leg][2], y, state.footTargets[leg].y, state.footTargets[leg].z, state.footLocked[leg]);
                    }
                    kneeJerk = Math.max(kneeJerk, kj);
                    if (thigh[leg][0] != null) {
                        Vector3f a = thigh[leg][0], b = thigh[leg][1], c = thigh[leg][2];
                        Vector3f second = new Vector3f(c).sub(new Vector3f(b).mul(2f)).add(a);
                        double jerk = Math.toDegrees(second.length());
                        if (DEBUG != null && DEBUG.equals(scenario.name() + (ik ? "+" : "-")) && jerk > 40) {
                            System.out.printf("JERK t=%.3f leg=%d thighJerk=%.1f knee=%.1f z=%.3f y=%.3f modelY=%.3f target=(%.3f,%.3f) locked=%s%n", t, leg, jerk, knee[leg][2], z, y,
                                    instance.nodesByName().get("Model").translation().y, state.footTargets[leg].y, state.footTargets[leg].z, state.footLocked[leg]);
                        }
                        thighJerk = Math.max(thighJerk, jerk);
                    }
                }

                float lock = context.curves.getOrDefault(lockCurves[leg], scenario.speed().at(t) < 0.3f ? 1f : 0f);
                if (i > 30 && lock > 0.5f) {
                    Vector3f corner = lowestCorner(lowers[leg]);
                    Vector3f sole = lowers[leg].globalMatrix().transformPosition(new Vector3f(0f, -0.375f, 0f));
                    Vector3f localCorner = state.modelToLocal.transformPosition(new Vector3f(corner));
                    Vector3f localSole = state.modelToLocal.transformPosition(new Vector3f(sole));
                    double wx = x + localSole.x;
                    double wz = z + localSole.z;
                    double center = scenario.terrain().height(wx, wz);
                    double ground = Math.max(center,
                            Math.max(scenario.terrain().height(wx, wz + FOOT_HALF), scenario.terrain().height(wx, wz - FOOT_HALF)));
                    double gap = (y + localCorner.y) - ground;
                    if (ground >= y - 0.6) {
                        if (DEBUG != null && DEBUG.equals(scenario.name() + (ik ? "+" : "-")) && gap > 0.1) {
                            System.out.printf("HANG t=%.3f leg=%d gap=%.3f ground=%.3f y=%.3f solez=%.3f lock=%.2f target=(%.3f,%.3f)%n", t, leg, gap, ground, y, wz, lock,
                                    state.footTargets[leg].y, state.footTargets[leg].z);
                        }
                        if (DEBUG != null && DEBUG.equals(scenario.name() + (ik ? "+" : "-")) && gap < -0.05) {
                            System.out.printf("SINK t=%.3f leg=%d gap=%.3f ground=%.3f y=%.3f solez=%.3f locked=%s target=(%.3f,%.3f)%n", t, leg, gap, ground, y, wz,
                                    state.footLocked[leg], state.footTargets[leg].y, state.footTargets[leg].z);
                        }
                        hang = Math.max(hang, gap);
                        sink = Math.max(sink, -gap);
                    }
                    stance++;
                    if (lockStart[leg] == null) lockStart[leg] = new double[]{wx, wz};
                    double drift = Math.hypot(wx - lockStart[leg][0], wz - lockStart[leg][1]);
                    if (DEBUG != null && DEBUG.equals(scenario.name() + (ik ? "+" : "-")) && drift > 0.02) {
                        var layer = (com.dimalab.storymodengine.client.model.animator.ControllerLayer) instance.animator().layer("als:locomotion");
                        System.out.printf("SLIDE t=%.3f leg=%d drift=%.3f locked=%s lock=%.2f state=%s solez=%.3f%n", t, leg, drift, state.footLocked[leg], lock,
                                layer.controller().stateId(), wz);
                    }
                    slide = Math.max(slide, drift);
                } else {
                    lockStart[leg] = null;
                }
            }
        }
        return new Result(kneeJerk, thighJerk, hang, sink, slide, stance);
    }

    static Vector3f lowestCorner(RuntimeNode lower) {
        Vector3f best = null;
        for (float cx : new float[]{-0.125f, 0.125f}) {
            for (float cz : new float[]{-0.125f, 0.125f}) {
                Vector3f corner = lower.globalMatrix().transformPosition(new Vector3f(cx, -0.375f, cz));
                if (best == null || corner.y < best.y) best = corner;
            }
        }
        return best;
    }
}

package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.api.model.LayerBlendMode;
import com.dimalab.storymodengine.client.model.animator.expr.AnimationExpression;
import com.dimalab.storymodengine.client.model.animator.expr.AnimationVectorExpression;

import java.util.ArrayList;
import java.util.List;

import static com.dimalab.storymodengine.client.model.animator.AnimationControllerTransitionSpec.ANY_STATE;

public final class AlsHumanoidPreset {

    public static final String ID = "storymodengine:als_humanoid";
    public static final String LAYER = "als:locomotion";

    private static final float WALK_SPEED = 2.16f;
    private static final float RUN_SPEED = 4.32f;
    private static final float SPRINT_SPEED = 5.61f;
    private static final float CROUCH_SPEED = 1.3f;

    private static final String GROUND = "query.loco_in_air == 0 && query.loco_mantle_phase < 0";
    private static final String MOVING = "query.loco_moving != 0";
    private static final String STILL = "query.loco_moving == 0";
    private static final String CROUCH = "query.loco_crouching != 0";
    private static final String STAND = "query.loco_crouching == 0";
    private static final String TURNING = "query.loco_turn_phase >= 0";
    private static final String LEFT_FOOT = "curve.cyclePhase < 0.5";
    private static final String RIGHT_FOOT = "curve.cyclePhase >= 0.5";

    private static final String[] TURNS = {"turn_l90", "turn_r90", "turn_l180", "turn_r180"};
    private static final String[] TURN_ANGLES = {
            "query.loco_turn_angle < 0 && query.loco_turn_angle > -135",
            "query.loco_turn_angle > 0 && query.loco_turn_angle < 135",
            "query.loco_turn_angle <= -135",
            "query.loco_turn_angle >= 135"};
    private static final String[] CROUCH_TURNS = {"crouch_turn_l90", "crouch_turn_r90"};
    private static final String[] CROUCH_TURN_ANGLES = {"query.loco_turn_angle < 0", "query.loco_turn_angle > 0"};
    private static final String[] STOPS = {"stop_walk_l", "stop_walk_r", "stop_run_l", "stop_run_r"};
    private static final String[] PIVOTS = {"pivot_l", "pivot_r"};
    private static final String[] STARTS = {"start_walk", "start_run"};
    private static final String[] AIR = {"air_stand", "air_move", "fall"};
    private static final String[] MANTLES = {"mantle_low", "mantle_mid", "mantle_high", "vault"};
    private static final String[] MANTLE_CONDITIONS = {
            "query.loco_mantle_type == 1",
            "query.loco_mantle_type == 2 && query.loco_mantle_height <= 1.75",
            "query.loco_mantle_type == 2 && query.loco_mantle_height > 1.75",
            "query.loco_mantle_type == 3"};

    private AlsHumanoidPreset() {
    }

    public static List<AnimatorLayerSpec> create() {
        List<AnimatorLayerSpec> layers = new ArrayList<>(StandardPlayerAnimatorPreset.create());
        layers.add(locomotion());
        layers.add(land("land_light", "(1 - query.loco_land_strength)"));
        layers.add(land("land_heavy", "query.loco_land_strength"));
        layers.add(ProceduralLayerSpec.of("als:lean", List.of(
                        new ProceduralBoneTransformSpec("Body", null,
                                vector("-query.loco_lean_forward * 8", "0", "-query.loco_lean_side * 10"), null)))
                .withPriority(2)
                .withBlendMode(LayerBlendMode.ADDITIVE)
                .withWeight(AnimationExpression.of("query.loco_weight"))
                .withMask(BoneMask.of("Body")));
        return layers;
    }

    private static AnimatorLayerSpec land(String clip, String strength) {
        return ClipAnimationLayerSpec.of("als:" + clip, clip)
                .withPlayMode(AnimationPlayMode.CLAMP_FOREVER)
                .withBlendMode(LayerBlendMode.ADDITIVE)
                .withPriority(3)
                .withWeight(AnimationExpression.of("query.loco_weight * (query.loco_land_phase < 1) * (query.loco_in_air == 0) * " + strength))
                .withPhase(AnimationExpression.of("query.loco_land_phase"))
                .withRemoveOnEnd(false);
    }

    private static AnimatorLayerSpec locomotion() {
        List<AnimationControllerStateSpec> states = new ArrayList<>();
        states.add(AnimationControllerStateSpec.of("idle", "idle"));
        states.add(AnimationControllerStateSpec.of("crouch_idle", "crouch_idle").withPlayMode(AnimationPlayMode.CLAMP_FOREVER));
        for (String turn : TURNS) {
            states.add(phased(turn, "query.loco_turn_phase"));
        }
        for (String turn : CROUCH_TURNS) {
            states.add(phased(turn, "query.loco_turn_phase"));
        }
        for (String start : STARTS) {
            states.add(clamped(start).withDistanceMatch("distance", "query.loco_start_distance"));
        }
        for (String stop : STOPS) {
            states.add(clamped(stop).withDistanceMatch("distance", "query.loco_stop_distance"));
        }
        for (String pivot : PIVOTS) {
            states.add(clamped(pivot));
        }
        states.add(AnimationControllerStateSpec.ofBlendSpace("moving", movingSpace()));
        states.add(AnimationControllerStateSpec.ofBlendSpace("crouch_moving", crouchSpace()));
        states.add(clamped("air_stand").withPlayMode(AnimationPlayMode.CLAMP_FOREVER));
        states.add(clamped("air_move").withPlayMode(AnimationPlayMode.CLAMP_FOREVER));
        states.add(AnimationControllerStateSpec.of("fall", "loco_air"));
        for (String mantle : MANTLES) {
            states.add(phased(mantle, "query.loco_mantle_phase"));
        }

        return AnimationControllerLayerSpec.of(LAYER, states, transitions())
                .withEntryState("idle")
                .withPriority(1)
                .withWeight(AnimationExpression.of("query.loco_weight"));
    }

    private static BlendSpaceSpec movingSpace() {
        List<BlendSpaceSpec.Sample> samples = new ArrayList<>();
        cardinals(samples, "walk", WALK_SPEED);
        cardinals(samples, "run", RUN_SPEED);
        samples.add(new BlendSpaceSpec.Sample(0f, SPRINT_SPEED, "sprint_f"));
        return BlendSpaceSpec.of("query.loco_cardinal", "query.loco_speed", true, samples)
                .withSpeed("query.loco_speed", 0.7f, 1.4f);
    }

    private static BlendSpaceSpec crouchSpace() {
        List<BlendSpaceSpec.Sample> samples = new ArrayList<>();
        cardinals(samples, "crouch_walk", CROUCH_SPEED);
        return BlendSpaceSpec.of("query.loco_cardinal", null, true, samples)
                .withSpeed("query.loco_speed", 0.5f, 1.6f);
    }

    private static void cardinals(List<BlendSpaceSpec.Sample> samples, String prefix, float speed) {
        samples.add(new BlendSpaceSpec.Sample(-90f, speed, prefix + "_l"));
        samples.add(new BlendSpaceSpec.Sample(0f, speed, prefix + "_f"));
        samples.add(new BlendSpaceSpec.Sample(90f, speed, prefix + "_r"));
        samples.add(new BlendSpaceSpec.Sample(180f, speed, prefix + "_b"));
    }

    private static List<AnimationControllerTransitionSpec> transitions() {
        List<AnimationControllerTransitionSpec> list = new ArrayList<>();

        for (int i = 0; i < MANTLES.length; i++) {
            list.add(t(ANY_STATE, MANTLES[i], "query.loco_mantle_phase >= 0 && " + MANTLE_CONDITIONS[i], 100, 0.1f));
        }
        list.add(t(ANY_STATE, "air_move", "query.loco_in_air != 0 && query.loco_mantle_phase < 0 && query.loco_air_time < 0.1"
                + " && query.loco_vertical_speed > 0.5 && query.loco_speed > 1.5", 90, 0.12f));
        list.add(t(ANY_STATE, "air_stand", "query.loco_in_air != 0 && query.loco_mantle_phase < 0 && query.loco_air_time < 0.1"
                + " && query.loco_vertical_speed > 0.5 && query.loco_speed <= 1.5", 90, 0.12f));
        list.add(t(ANY_STATE, "fall", "query.loco_in_air != 0 && query.loco_mantle_phase < 0 && query.loco_vertical_speed < -1"
                + " && (query.loco_air_time >= 0.1 || query.loco_vertical_speed < -4)", 89, 0.2f));

        List<String> landing = new ArrayList<>(List.of(AIR));
        landing.addAll(List.of(MANTLES));
        for (String from : landing) {
            list.add(t(from, "crouch_moving", GROUND + " && " + CROUCH + " && " + MOVING, 80, 0.15f));
            list.add(t(from, "crouch_idle", GROUND + " && " + CROUCH + " && " + STILL, 80, 0.2f));
            list.add(t(from, "moving", GROUND + " && " + STAND + " && " + MOVING, 80, 0.15f));
            list.add(t(from, "idle", GROUND + " && " + STAND + " && " + STILL, 79, 0.25f));
        }

        for (int i = 0; i < TURNS.length; i++) {
            list.add(t("idle", TURNS[i], TURNING + " && " + STILL + " && " + TURN_ANGLES[i], 60, 0.1f));
        }
        list.add(t("idle", "crouch_idle", CROUCH, 70, 0.2f));
        list.add(t("idle", "start_walk", startCondition("query.loco_gait == 0"), 55, 0.1f));
        list.add(t("idle", "start_run", startCondition("query.loco_gait != 0"), 55, 0.1f));
        list.add(t("idle", "moving", MOVING, 50, 0.15f));

        for (String turn : TURNS) {
            list.add(t(turn, "crouch_idle", CROUCH, 70, 0.2f));
            list.add(t(turn, "moving", MOVING, 55, 0.15f));
            list.add(t(turn, "idle", "query.loco_turn_phase < 0", 50, 0.2f));
        }

        for (String start : STARTS) {
            list.add(t(start, "crouch_moving", CROUCH, 70, 0.15f));
            list.add(t(start, "idle", STILL + " && query.loco_has_input == 0", 52, 0.2f));
            list.add(t(start, "moving", "query.state_time >= 0.3", 50, 0.2f));
        }

        list.add(t("moving", "crouch_moving", CROUCH, 70, 0.15f));
        list.add(t("moving", "pivot_l", "query.loco_pivot != 0 && " + LEFT_FOOT, 62, 0.1f));
        list.add(t("moving", "pivot_r", "query.loco_pivot != 0 && " + RIGHT_FOOT, 62, 0.1f));
        String stopping = "query.loco_has_input == 0 && query.loco_stop_distance > 0.02 && abs(query.loco_direction) < 60";
        list.add(t("moving", "stop_run_l", stopping + " && query.loco_speed > 3.2 && " + LEFT_FOOT, 60, 0.12f));
        list.add(t("moving", "stop_run_r", stopping + " && query.loco_speed > 3.2 && " + RIGHT_FOOT, 60, 0.12f));
        list.add(t("moving", "stop_walk_l", stopping + " && query.loco_speed <= 3.2 && " + LEFT_FOOT, 60, 0.12f));
        list.add(t("moving", "stop_walk_r", stopping + " && query.loco_speed <= 3.2 && " + RIGHT_FOOT, 60, 0.12f));
        list.add(t("moving", "idle", STILL, 50, 0.25f));

        for (String stop : STOPS) {
            list.add(t(stop, "crouch_idle", CROUCH, 70, 0.2f));
            list.add(t(stop, "moving", "query.loco_has_input != 0 && " + MOVING, 62, 0.15f));
            list.add(t(stop, "idle", "query.state_time >= 0.5", 50, 0.25f));
        }

        for (String pivot : PIVOTS) {
            list.add(t(pivot, "crouch_moving", CROUCH, 70, 0.15f));
            list.add(t(pivot, "idle", STILL, 51, 0.2f));
            list.add(t(pivot, "moving", "query.state_time >= 0.3", 50, 0.15f));
        }

        for (int i = 0; i < CROUCH_TURNS.length; i++) {
            list.add(t("crouch_idle", CROUCH_TURNS[i], TURNING + " && " + STILL + " && " + CROUCH_TURN_ANGLES[i], 60, 0.1f));
        }
        list.add(t("crouch_idle", "idle", STAND, 70, 0.2f));
        list.add(t("crouch_idle", "crouch_moving", MOVING, 50, 0.15f));

        for (String turn : CROUCH_TURNS) {
            list.add(t(turn, "idle", STAND, 70, 0.2f));
            list.add(t(turn, "crouch_moving", MOVING, 55, 0.15f));
            list.add(t(turn, "crouch_idle", "query.loco_turn_phase < 0", 50, 0.2f));
        }

        list.add(t("crouch_moving", "moving", STAND + " && " + MOVING, 70, 0.15f));
        list.add(t("crouch_moving", "idle", STAND + " && " + STILL, 70, 0.2f));
        list.add(t("crouch_moving", "crouch_idle", STILL, 50, 0.2f));
        return list;
    }

    private static String startCondition(String gait) {
        return STAND + " && query.loco_has_input != 0 && query.loco_speed > 0.2 && abs(query.loco_direction) < 45 && " + gait;
    }

    private static AnimationControllerStateSpec phased(String id, String phase) {
        return new AnimationControllerStateSpec(id, id, AnimationPlayMode.CLAMP_FOREVER, AnimationExpression.ONE)
                .withPhase(AnimationExpression.of(phase));
    }

    private static AnimationControllerStateSpec clamped(String id) {
        return new AnimationControllerStateSpec(id, id, AnimationPlayMode.CLAMP_FOREVER, AnimationExpression.ONE);
    }

    private static AnimationControllerTransitionSpec t(String from, String to, String condition, int priority, float duration) {
        return new AnimationControllerTransitionSpec(from, to, AnimationExpression.of(condition),
                AnimationExpression.of(Float.toString(duration)), priority, null, true);
    }

    private static AnimationVectorExpression vector(String x, String y, String z) {
        return AnimationVectorExpression.of(x, y, z);
    }
}

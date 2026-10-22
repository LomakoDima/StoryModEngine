package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.api.model.LayerBlendMode;
import com.dimalab.storymodengine.client.model.animator.expr.AnimationExpression;
import com.dimalab.storymodengine.client.model.animator.expr.AnimationVectorExpression;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.dimalab.storymodengine.client.model.animator.AnimationControllerTransitionSpec.ANY_STATE;

public final class StandardPlayerAnimatorPreset {

    public static final String ID = "storymodengine:standard_player";
    public static final String STILL_STATE = "still";

    private static final Set<String> LOOPED_STATES = Set.of("idle", "walk", "run", "sneak", "levitation", "mining", "eating");
    private static final Set<String> CLAMPED_STATES = Set.of("death", "sit", "sleep", "lay");

    public static final String HEAD_YAW = "lerp(query.head_body_y_delta, query.loco_head_yaw, query.loco_enabled)";
    private static final String PITCH_PHASE = "(query.head_x_rotation + 90) / 180";
    private static final String FP_RIGHT = "query.fp_right * (1 - query.fp_look_down)";
    private static final String FP_LEFT = "query.fp_left * (1 - query.fp_look_down)";
    private static final String TP_RIGHT = "(1 - " + FP_RIGHT + ")";
    private static final String TP_LEFT = "(1 - " + FP_LEFT + ")";
    private static final String TP_BOTH = "(1 - query.is_first_person * (1 - query.fp_look_down))";
    private static final String LOOK_WEIGHT = "(1 - query.is_fall_flying_pose) * (1 - query.swim_amount) * (1 - query.is_sleeping)";

    private StandardPlayerAnimatorPreset() {
    }

    public static List<AnimatorLayerSpec> create() {
        List<AnimatorLayerSpec> layers = new ArrayList<>();
        layers.add(locomotion());


        layers.add(clip("swim", "swim", LayerBlendMode.OVERRIDE, 10, "query.swim_amount * (query.is_using_item == 0)", "query.swim_phase", true));
        layers.add(clip("swim_legs", "swim_legs", LayerBlendMode.OVERRIDE, 10, "query.swim_amount", "query.swim_leg_phase", true));
        layers.add(clip("fall_flying", "fall_flying", LayerBlendMode.OVERRIDE, 11, "query.is_fall_flying_pose", null, true));
        layers.add(ProceduralLayerSpec.of("standard_player:sleep_root", List.of(
                        new ProceduralBoneTransformSpec("Model", vector("0", "0", "0"), vector("0", "0", "0"), null)))
                .withPriority(15)
                .withBlendMode(LayerBlendMode.OVERRIDE)
                .withWeight(AnimationExpression.of("query.is_player * query.is_sleeping"))
                .withMask(BoneMask.of("Model")));
        layers.add(clip("crouch_walk", "crouch_walk", LayerBlendMode.ADDITIVE, 5,
                "query.is_sneaking * query.limb_swing_amount * (1 - query.swim_amount)", "query.limb_phase", true));
        layers.add(clip("row_right", "row_right", LayerBlendMode.OVERRIDE, 13, "query.in_boat", "query.row_right", true));
        layers.add(clip("row_left", "row_left", LayerBlendMode.OVERRIDE, 13, "query.in_boat", "query.row_left", true));
        layers.add(clip("spin_attack", "spin_attack", LayerBlendMode.OVERRIDE, 34, "query.is_auto_spin_attack", null, true));
        layers.add(clip("climb", "climb", LayerBlendMode.OVERRIDE, 12,
                "(query.is_climbing != 0 && query.is_on_ground == 0 && query.swim_amount <= 0 && query.is_fall_flying_pose == 0)",
                "query.climb_phase", true));

        layers.add(lookLayer());
        layers.add(ProceduralLayerSpec.of("standard_player:look_player", List.of(
                        new ProceduralBoneTransformSpec("Head", null,
                                vector("-query.head_x_rotation * 0.35", "-" + HEAD_YAW + " * 0.38", "0"), null)))
                .withPriority(21)
                .withBlendMode(LayerBlendMode.ADDITIVE)
                .withWeight(AnimationExpression.of("query.is_player * " + LOOK_WEIGHT))
                .withMask(BoneMask.of("Head")));
        layers.add(ClipAnimationLayerSpec.of("standard_player:face_angry", "face-angry")
                .withPlayMode(AnimationPlayMode.LOOP)
                .withWeight(AnimationExpression.of("query.is_alive != 0.0 && query.has_target != 0.0"))
                .withPriority(25)
                .withBlendMode(LayerBlendMode.ADDITIVE)
                .withMask(BoneMask.of("LeftUp", "RightUp", "LeftBrow", "RightBrow", "Brows"))
                .withRemoveOnEnd(false));

        armLayers(layers, "right", TP_RIGHT, "query.arm_pose_right");
        armLayers(layers, "left", TP_LEFT, "query.arm_pose_left");

        layers.add(clip("bow_right", "bow_right", LayerBlendMode.OVERRIDE, 32,
                bowWeight("right"), PITCH_PHASE, false));
        layers.add(clip("bow_left", "bow_left", LayerBlendMode.OVERRIDE, 32,
                bowWeight("left"), PITCH_PHASE, false));
        layers.add(clip("bow_draw_right", "bow_draw_right", LayerBlendMode.ADDITIVE, 34,
                "(query.two_hand_pose == 3 && query.two_hand_left == 0) * " + TP_BOTH, "query.bow_pull", false));
        layers.add(clip("bow_draw_left", "bow_draw_left", LayerBlendMode.ADDITIVE, 34,
                "(query.two_hand_pose == 3 && query.two_hand_left == 1) * " + TP_BOTH, "query.bow_pull", false));
        layers.add(clip("bow_release_right", "bow_release_right", LayerBlendMode.ADDITIVE, 35,
                "(query.bow_release_right > 0) * " + TP_BOTH, "query.bow_release_right", false));
        layers.add(clip("bow_release_left", "bow_release_left", LayerBlendMode.ADDITIVE, 35,
                "(query.bow_release_left > 0) * " + TP_BOTH, "query.bow_release_left", false));
        layers.add(clip("crossbow_hold_right", "crossbow_hold_right", LayerBlendMode.OVERRIDE, 32,
                "(query.two_hand_pose == 6 && query.two_hand_left == 0) * " + TP_BOTH, PITCH_PHASE, false));
        layers.add(clip("crossbow_hold_left", "crossbow_hold_left", LayerBlendMode.OVERRIDE, 32,
                "(query.two_hand_pose == 6 && query.two_hand_left == 1) * " + TP_BOTH, PITCH_PHASE, false));
        layers.add(clip("crossbow_charge_right", "crossbow_charge_right", LayerBlendMode.OVERRIDE, 32,
                "(query.two_hand_pose == 5 && query.two_hand_left == 0) * " + TP_BOTH, "query.crossbow_charge", false));
        layers.add(clip("crossbow_charge_left", "crossbow_charge_left", LayerBlendMode.OVERRIDE, 32,
                "(query.two_hand_pose == 5 && query.two_hand_left == 1) * " + TP_BOTH, "query.crossbow_charge", false));

        layers.add(clip("trident_throw_right", "trident_throw_right", LayerBlendMode.OVERRIDE, 36,
                "(query.trident_throw_right > 0) * " + TP_RIGHT, "query.trident_throw_right", false));
        layers.add(clip("trident_throw_left", "trident_throw_left", LayerBlendMode.OVERRIDE, 36,
                "(query.trident_throw_left > 0) * " + TP_LEFT, "query.trident_throw_left", false));
        layers.add(clip("respawn_rise", "respawn_rise", LayerBlendMode.OVERRIDE, 37,
                "query.respawn_progress < 1", "query.respawn_progress", false));
        String[] dodges = {"dodge_forward", "dodge_back", "dodge_left", "dodge_right"};
        for (int i = 0; i < dodges.length; i++) {
            layers.add(clip(dodges[i], dodges[i], LayerBlendMode.OVERRIDE, 39,
                    "(query.dodge_progress > 0 && query.dodge_dir == " + i + ")", "query.dodge_progress", false));
        }
        layers.add(aimYaw("RightArm", "query.aim_right * " + TP_RIGHT));
        layers.add(aimYaw("LeftArm", "query.aim_left * " + TP_LEFT));

        layers.add(clip("swing_right", "swing_right", LayerBlendMode.ADDITIVE, 40,
                "(query.attack_anim > 0 && query.swing_left == 0) * " + TP_RIGHT, "query.attack_anim", false));
        layers.add(clip("swing_left", "swing_left", LayerBlendMode.ADDITIVE, 40,
                "(query.attack_anim > 0 && query.swing_left == 1) * " + TP_LEFT, "query.attack_anim", false));
        layers.add(swingPitch("RightArm", "(query.attack_anim > 0 && query.swing_left == 0) * " + TP_RIGHT));
        layers.add(swingPitch("LeftArm", "(query.attack_anim > 0 && query.swing_left == 1) * " + TP_LEFT));

        layers.add(ProceduralLayerSpec.of("standard_player:fp_torso", List.of(
                        new ProceduralBoneTransformSpec("Body", null, vector("0", "0", "0"), null),
                        new ProceduralBoneTransformSpec("BodyUp", null, vector("0", "0", "0"), null)))
                .withPriority(50)
                .withBlendMode(LayerBlendMode.OVERRIDE)
                .withWeight(AnimationExpression.of("query.is_first_person * (1 - query.swim_amount)"))
                .withMask(BoneMask.of("Body", "BodyUp")));
        layers.add(ProceduralLayerSpec.of("standard_player:fp_root", List.of(
                        new ProceduralBoneTransformSpec("Model", vector("0", "0", "0"), null, null)))
                .withPriority(51)
                .withBlendMode(LayerBlendMode.OVERRIDE)
                .withWeight(AnimationExpression.of("query.is_first_person * (query.is_passenger == 0) * (query.is_crouching == 0) * (1 - query.swim_amount)"))
                .withMask(BoneMask.of("Model")));

        return layers;
    }

    private static AnimatorLayerSpec locomotion() {
        List<AnimationControllerStateSpec> states = new ArrayList<>();
        for (String animation : List.of("death", "sleep", "mining", "sit", "eating", "sneak", "run", "levitation", "walk", "idle")) {
            states.add(stateFor(animation));
        }
        states.add(new AnimationControllerStateSpec(STILL_STATE, "idle", AnimationPlayMode.LOOP, AnimationExpression.of("1")));
        return AnimationControllerLayerSpec.of("standard_player:locomotion", states, locomotionTransitions()).withEntryState("idle");
    }

    private static AnimatorLayerSpec lookLayer() {
        return ProceduralLayerSpec.of("standard_player:look_procedural", List.of(
                        new ProceduralBoneTransformSpec("Head", null,
                                vector("-query.head_x_rotation * 0.65", "-" + HEAD_YAW + " * 0.62", "0"), null),
                        new ProceduralBoneTransformSpec("LeftEye",
                                vector("clamp(" + HEAD_YAW + ", -18, 18) * 0.0017361", "clamp(query.head_x_rotation, -10, 10) * 0.0002", "0"), null, null),
                        new ProceduralBoneTransformSpec("RightEye",
                                vector("clamp(" + HEAD_YAW + ", -18, 18) * 0.0017361", "clamp(query.head_x_rotation, -10, 10) * 0.0002", "0"), null, null)))
                .withPriority(20)
                .withBlendMode(LayerBlendMode.ADDITIVE)
                .withWeight(AnimationExpression.of(LOOK_WEIGHT))
                .withMask(BoneMask.of("Head", "BodyUp", "LeftArm", "RightArm", "LeftEye", "RightEye"));
    }

    private static void armLayers(List<AnimatorLayerSpec> layers, String side, String thirdPerson, String pose) {
        layers.add(clip("block_" + side, "block_" + side, LayerBlendMode.ADDITIVE, 30, "(" + pose + " == 2) * " + thirdPerson, null, false));
        layers.add(clip("trident_charge_" + side, "trident_charge_" + side, LayerBlendMode.OVERRIDE, 31, "(" + pose + " == 4) * " + thirdPerson, "query.spear_charge", false));
        layers.add(clip("brush_" + side, "brush_" + side, LayerBlendMode.ADDITIVE, 30, "(" + pose + " == 9) * " + thirdPerson, null, false));
        layers.add(clip("spyglass_" + side, "spyglass_" + side, LayerBlendMode.OVERRIDE, 31, "(" + pose + " == 7) * " + thirdPerson, PITCH_PHASE, false));
        layers.add(clip("horn_" + side, "horn_" + side, LayerBlendMode.OVERRIDE, 31, "(" + pose + " == 8) * " + thirdPerson, PITCH_PHASE, false));
    }

    private static String bowWeight(String side) {
        String drawing = "(query.two_hand_pose == 3 && query.two_hand_left == " + (side.equals("left") ? "1" : "0") + ")";
        String release = "query.bow_release_" + side;
        return "(" + drawing + " + (1 - " + drawing + ") * (" + release + " > 0) * clamp(2 - 2 * " + release + ", 0, 1)) * " + TP_BOTH;
    }

    private static AnimatorLayerSpec aimYaw(String bone, String weight) {
        return ProceduralLayerSpec.of("standard_player:aim_yaw_" + bone, List.of(
                        new ProceduralBoneTransformSpec(bone, null, vector("0", "-" + HEAD_YAW + "", "0"), null)))
                .withPriority(33)
                .withBlendMode(LayerBlendMode.PARENT_ADDITIVE)
                .withWeight(AnimationExpression.of(weight))
                .withMask(BoneMask.of(bone));
    }

    private static AnimatorLayerSpec swingPitch(String bone, String weight) {
        return ProceduralLayerSpec.of("standard_player:swing_pitch_" + bone, List.of(
                        new ProceduralBoneTransformSpec(bone, null,
                                vector("-0.75 * query.head_x_rotation * sin(query.attack_anim * 180)", "0", "0"), null)))
                .withPriority(41)
                .withBlendMode(LayerBlendMode.ADDITIVE)
                .withWeight(AnimationExpression.of(weight))
                .withMask(BoneMask.of(bone));
    }

    private static ClipAnimationLayerSpec clip(String id, String animation, LayerBlendMode blendMode, int priority,
                                               String weight, String phase, boolean loop) {
        ClipAnimationLayerSpec spec = ClipAnimationLayerSpec.of("standard_player:" + id, animation)
                .withPlayMode(loop ? AnimationPlayMode.LOOP : AnimationPlayMode.CLAMP_FOREVER)
                .withBlendMode(blendMode)
                .withPriority(priority)
                .withWeight(AnimationExpression.of(weight))
                .withRemoveOnEnd(false);
        return phase == null ? spec : spec.withPhase(AnimationExpression.of(phase));
    }

    private static AnimationControllerStateSpec stateFor(String animation) {
        AnimationPlayMode playMode = CLAMPED_STATES.contains(animation) ? AnimationPlayMode.CLAMP_FOREVER
                : LOOPED_STATES.contains(animation) ? AnimationPlayMode.LOOP
                : AnimationPlayMode.ONCE;
        return new AnimationControllerStateSpec(animation, clipFor(animation), playMode, AnimationExpression.of(stateSpeedExpression(animation)));
    }

    private static String clipFor(String state) {
        return switch (state) {
            case "walk" -> "loco_walk";
            case "run" -> "loco_run";
            case "levitation" -> "loco_air";
            case "sneak" -> "crouch_idle";
            case "death" -> "death_fall";
            default -> state;
        };
    }

    private static String stateSpeedExpression(String animation) {
        return switch (animation) {
            case "walk" -> "clamp(query.movement_animation_speed / 5.1, 0.5, 1.3)";
            case "sneak" -> "clamp(query.movement_animation_speed / 2.0, 0.4, 1.5)";
            case "run" -> "clamp(query.movement_animation_speed / 5.0, 0.6, 1.3)";
            default -> "1";
        };
    }

    private static List<AnimationControllerTransitionSpec> locomotionTransitions() {
        return List.of(
                transition("death", "query.death_progress > 0.0", 100, "0.1"),
                transition("sleep", "query.is_alive != 0.0 && query.is_sleeping != 0.0", 95, "0.2"),
                transition("mining", "query.is_alive != 0.0 && query.is_player == 0.0 && query.is_breaking_block != 0.0", 85, "0.1"),
                transition("sit", "query.is_alive != 0.0 && query.is_passenger != 0.0", 83, "0.2"),
                transition("eating", "query.is_alive != 0.0 && query.is_eating != 0.0", 82, "0.15"),
                transition("sneak", "query.is_alive != 0.0 && query.is_sneaking != 0.0 && query.swim_amount <= 0.0", 80, "0.18"),
                transition(STILL_STATE, "query.is_alive != 0.0 && (query.is_fall_flying_pose != 0.0 || query.swim_amount > 0.0 || (query.is_climbing != 0.0 && query.is_on_ground == 0.0))", 79, "0.2"),
                transition("levitation", "query.is_alive != 0.0 && query.is_flying != 0.0", 75, "0.25"),
                transition("run", "query.is_alive != 0.0 && query.is_sprinting != 0.0 && query.horizontal_speed > 0.02", 70, "0.18"),
                transition("levitation", "query.is_alive != 0.0 && query.is_on_ground == 0.0", 60, "0.18"),
                transition("walk", "query.is_alive != 0.0 && query.horizontal_speed > 0.02", 50, "0.18"),
                transition("idle", "query.is_alive != 0.0 && query.horizontal_speed <= 0.02", 0, "0.18"));
    }

    private static AnimationControllerTransitionSpec transition(String to, String condition, int priority, String duration) {
        return new AnimationControllerTransitionSpec(ANY_STATE, to, AnimationExpression.of(condition), AnimationExpression.of(duration), priority, null);
    }

    private static AnimationVectorExpression vector(String x, String y, String z) {
        return AnimationVectorExpression.of(x, y, z);
    }
}

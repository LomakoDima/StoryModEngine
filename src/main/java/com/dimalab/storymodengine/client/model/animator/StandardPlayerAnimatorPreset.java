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

    private static final Set<String> LOOPED_STATES = Set.of("idle", "walk", "run", "sneak", "levitation", "mining");
    private static final Set<String> CLAMPED_STATES = Set.of("death", "sit", "sleep", "lay");

    private StandardPlayerAnimatorPreset() {
    }

    public static List<AnimatorLayerSpec> create() {
        List<AnimationControllerStateSpec> states = new ArrayList<>();
        for (String animation : List.of("death", "attack", "mining", "sneak", "run", "levitation", "walk", "idle")) {
            states.add(stateFor(animation));
        }

        AnimatorLayerSpec locomotion = AnimationControllerLayerSpec.of(
                "standard_player:locomotion", states, locomotionTransitions()).withEntryState("idle");

        AnimatorLayerSpec lookProcedural = ProceduralLayerSpec.of("standard_player:look_procedural", List.of(
                        new ProceduralBoneTransformSpec("Head", null,
                                vector("-query.head_x_rotation * 0.65", "-query.head_body_y_delta * 0.62", "0"), null),
                        new ProceduralBoneTransformSpec("LeftEye",
                                vector("clamp(query.head_body_y_delta, -18, 18) * 0.0017361", "clamp(query.head_x_rotation, -10, 10) * 0.0002", "0"), null, null),
                        new ProceduralBoneTransformSpec("RightEye",
                                vector("clamp(query.head_body_y_delta, -18, 18) * 0.0017361", "clamp(query.head_x_rotation, -10, 10) * 0.0002", "0"), null, null)))
                .withPriority(20)
                .withBlendMode(LayerBlendMode.ADDITIVE)
                .withMask(BoneMask.of("Head", "BodyUp", "LeftArm", "RightArm", "LeftEye", "RightEye"));

        AnimatorLayerSpec angryFace = ClipAnimationLayerSpec.of("standard_player:face_angry", "face-angry")
                .withPlayMode(AnimationPlayMode.LOOP)
                .withWeight(AnimationExpression.of("query.is_alive != 0.0 && query.has_target != 0.0"))
                .withPriority(25)
                .withBlendMode(LayerBlendMode.ADDITIVE)
                .withMask(BoneMask.of("LeftUp", "RightUp", "LeftBrow", "RightBrow", "Brows"));

        return List.of(locomotion, lookProcedural, angryFace);
    }

    private static AnimationControllerStateSpec stateFor(String animation) {
        AnimationPlayMode playMode = CLAMPED_STATES.contains(animation) ? AnimationPlayMode.CLAMP_FOREVER
                : LOOPED_STATES.contains(animation) ? AnimationPlayMode.LOOP
                : AnimationPlayMode.ONCE;
        return new AnimationControllerStateSpec(animation, animation, playMode, AnimationExpression.of(stateSpeedExpression(animation)));
    }

    private static String stateSpeedExpression(String animation) {
        return switch (animation) {
            case "walk", "sneak" -> "query.movement_animation_speed / 2.0";
            case "run" -> "query.movement_animation_speed / 4.0";
            default -> "1";
        };
    }

    private static List<AnimationControllerTransitionSpec> locomotionTransitions() {
        return List.of(
                transition("death", "query.death_progress > 0.0", 100, "0.1"),
                transition("attack", "query.is_alive != 0.0 && query.is_swinging != 0.0", 90, "0.08"),
                transition("mining", "query.is_alive != 0.0 && query.is_breaking_block != 0.0", 85, "0.1"),
                transition("sneak", "query.is_alive != 0.0 && query.is_sneaking != 0.0", 80, "0.18"),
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

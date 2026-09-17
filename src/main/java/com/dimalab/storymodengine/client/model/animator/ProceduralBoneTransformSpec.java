package com.dimalab.storymodengine.client.model.animator;

import com.dimalab.storymodengine.client.model.animator.expr.AnimationVectorExpression;

public record ProceduralBoneTransformSpec(
        String bone,
        AnimationVectorExpression translation,
        AnimationVectorExpression rotation,
        AnimationVectorExpression scale
) {
}

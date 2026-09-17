package com.dimalab.storymodengine.client.model.animator.expr;

public record AnimationExpression(String source) {

    public static final AnimationExpression ZERO = new AnimationExpression("0");
    public static final AnimationExpression ONE = new AnimationExpression("1");
    public static final AnimationExpression TRUE = new AnimationExpression("true");
    public static final AnimationExpression FALSE = new AnimationExpression("false");

    public static AnimationExpression of(String source) {
        return new AnimationExpression(source);
    }
}

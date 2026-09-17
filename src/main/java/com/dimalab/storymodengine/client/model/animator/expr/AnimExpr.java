package com.dimalab.storymodengine.client.model.animator.expr;

import com.dimalab.storymodengine.common.logging.EngineLog;
import org.joml.Vector3f;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap.KeySetView;

public final class AnimExpr {

    private static final ConcurrentHashMap<String, CompiledExpression> CACHE = new ConcurrentHashMap<>();
    private static final KeySetView<String, Boolean> WARNED = ConcurrentHashMap.newKeySet();

    private AnimExpr() {
    }

    public static float evalFloat(AnimationExpression expression, AnimEvalContext context, float defaultValue) {
        String source = expression.source();
        if (source == null || source.isBlank()) {
            return defaultValue;
        }
        return compile(source).eval(context);
    }

    public static boolean evalBool(AnimationExpression expression, AnimEvalContext context, boolean defaultValue) {
        return evalFloat(expression, context, defaultValue ? 1f : 0f) != 0f;
    }

    public static Vector3f evalVector(AnimationVectorExpression expression, AnimEvalContext context) {
        return new Vector3f(
                evalFloat(expression.x(), context, 0f),
                evalFloat(expression.y(), context, 0f),
                evalFloat(expression.z(), context, 0f));
    }

    private static CompiledExpression compile(String source) {
        return CACHE.computeIfAbsent(source, AnimExpr::compileOrFallback);
    }

    private static CompiledExpression compileOrFallback(String source) {
        Float literal = tryParseLiteral(source);
        if (literal != null) {
            return new CompiledExpression(new ExprNode.NumberLiteral(literal));
        }
        try {
            return new CompiledExpression(ExpressionParser.parse(source));
        } catch (ExpressionSyntaxException e) {
            if (WARNED.add(source)) {
                EngineLog.channel("Animation").warn("Bad animation expression '{}': {} — treating as 0", source, e.getMessage());
            }
            return new CompiledExpression(new ExprNode.NumberLiteral(0f));
        }
    }

    private static Float tryParseLiteral(String source) {
        try {
            return Float.parseFloat(source);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static Set<String> warnedSources() {
        return WARNED;
    }
}

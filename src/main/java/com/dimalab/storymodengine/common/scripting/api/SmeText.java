package com.dimalab.storymodengine.common.scripting.api;

import com.dimalab.storymodengine.api.flow.Evaluator;
import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.scripting.ast.ExprNode;
import com.dimalab.storymodengine.common.scripting.ast.LiteralExprNode;
import com.dimalab.storymodengine.common.scripting.ast.SmeValueType;
import com.dimalab.storymodengine.common.scripting.ast.SourcePos;
import com.dimalab.storymodengine.common.scripting.compiler.CompileContext;
import com.dimalab.storymodengine.common.scripting.compiler.ExprCompiler;
import com.dimalab.storymodengine.common.scripting.parser.SmeParser;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class SmeText {

    private static final Map<String, SmeValueType> VAR_TYPES = new ConcurrentHashMap<>();
    private static final Map<String, Optional<Evaluator<Object>>> CACHE = new ConcurrentHashMap<>();

    private SmeText() {
    }

    public static void reset() {
        VAR_TYPES.clear();
        CACHE.clear();
    }

    public static void declare(Map<String, SmeValueType> varTypes) {
        VAR_TYPES.putAll(varTypes);
        CACHE.clear();
    }

    public static String resolve(FlowContext context, String text) {
        if (text == null) return null;
        if (text.indexOf('{') < 0) {
            return SmeParser.unescape(text);
        }
        Optional<Evaluator<Object>> evaluator = CACHE.computeIfAbsent(text, SmeText::compile);
        if (evaluator.isEmpty()) return SmeParser.unescape(text);
        try {
            return SmeValues.text(evaluator.get().evaluate(context));
        } catch (RuntimeException e) {
            EngineLog.channel("SME").warn("text '{}' failed to resolve: {}", text, e.toString());
            return text;
        }
    }

    private static Optional<Evaluator<Object>> compile(String text) {
        ExprNode expr = SmeParser.interpolate("text", new SourcePos("text", 1, 1), text);
        if (expr instanceof LiteralExprNode) return Optional.empty();
        return Optional.of(new ExprCompiler(new CompileContext("text", null, Map.copyOf(VAR_TYPES))).compileValue(expr));
    }
}

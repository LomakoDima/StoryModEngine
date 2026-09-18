package com.dimalab.storymodengine.common.actor;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.FlowManager;
import com.dimalab.storymodengine.common.flow.registry.FlowRegistry;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.scripting.ast.SourcePos;
import com.dimalab.storymodengine.common.scripting.ast.StoryNode;
import com.dimalab.storymodengine.common.scripting.compiler.CompileContext;
import com.dimalab.storymodengine.common.scripting.compiler.SequenceCompiler;
import com.dimalab.storymodengine.common.scripting.diagnostics.Severity;
import com.dimalab.storymodengine.common.scripting.diagnostics.SmeDiagnostic;
import com.dimalab.storymodengine.common.scripting.lexer.LexResult;
import com.dimalab.storymodengine.common.scripting.lexer.SmeLexer;
import com.dimalab.storymodengine.common.scripting.parser.SmeParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ActorScripts {

    private record Compiled(String source, ResourceLocation flowId, boolean ok) {
    }

    private static final Map<UUID, Compiled> CACHE = new ConcurrentHashMap<>();

    private ActorScripts() {
    }

    public static boolean run(UUID actor, String actorName, String source, ServerPlayer player) {
        Compiled compiled = CACHE.get(actor);
        if (compiled == null || !compiled.source.equals(source)) {
            compiled = compile(actor, actorName, source);
            CACHE.put(actor, compiled);
        }
        if (!compiled.ok) {
            return false;
        }
        FlowManager.start(compiled.flowId, player);
        return true;
    }

    public static void forget(UUID actor) {
        CACHE.remove(actor);
    }

    private static Compiled compile(UUID actor, String actorName, String source) {
        ResourceLocation flowId = new ResourceLocation(StoryModEngine.MODID, "actor_trigger/" + actor.toString().replace("-", ""));
        String file = "actor:" + actorName;
        if (source.isBlank()) {
            return new Compiled(source, flowId, false);
        }
        try {
            LexResult lexed = SmeLexer.lex(file, source);
            if (report(actorName, lexed.diagnostics())) {
                return new Compiled(source, flowId, false);
            }
            SmeParser.StatementsResult parsed = SmeParser.parseStatements(file, lexed.tokens());
            if (report(actorName, parsed.diagnostics())) {
                return new Compiled(source, flowId, false);
            }
            StoryNode story = new StoryNode(new SourcePos(file, 1, 1), "actor_" + actorName, List.of(), List.of());
            Flow flow = new SequenceCompiler(new CompileContext(file, story, Map.of())).compile(parsed.statements());
            FlowRegistry.register(flowId, flow);
            return new Compiled(source, flowId, true);
        } catch (Exception e) {
            EngineLog.channel("Actor").error("Trigger '" + actorName + "': the action could not be compiled", e);
            return new Compiled(source, flowId, false);
        }
    }

    private static boolean report(String actorName, List<SmeDiagnostic> diagnostics) {
        boolean failed = false;
        for (SmeDiagnostic diagnostic : diagnostics) {
            if (diagnostic.severity() == Severity.ERROR) {
                failed = true;
                EngineLog.channel("Actor").warn("Trigger '{}': {}", actorName, diagnostic.format());
            }
        }
        return failed;
    }
}

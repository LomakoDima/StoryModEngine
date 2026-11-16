package com.dimalab.storymodengine.common.scripting.compiler;

import com.dimalab.storymodengine.api.event.Event;
import com.dimalab.storymodengine.api.flow.Evaluator;
import com.dimalab.storymodengine.common.cinematic.CinematicManager;
import com.dimalab.storymodengine.common.dialogue.DialogueSystem;
import com.dimalab.storymodengine.common.entity.EntityTargeting;
import com.dimalab.storymodengine.common.entity.data.EntityDataAccess;
import com.dimalab.storymodengine.common.entity.npc.NpcDestroyBlockTask;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.dimalab.storymodengine.common.entity.npc.NpcLookup;
import com.dimalab.storymodengine.common.entity.npc.NpcMoveToTask;
import com.dimalab.storymodengine.common.entity.search.AwaitEntityTask;
import com.dimalab.storymodengine.common.entity.search.EntitySearch;
import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.flow.FlowManager;
import com.dimalab.storymodengine.common.flow.Result;
import com.dimalab.storymodengine.common.flow.Scope;
import com.dimalab.storymodengine.common.flow.Task;
import com.dimalab.storymodengine.common.scripting.api.SmeValues;
import com.dimalab.storymodengine.common.flow.wait.PersistentWaitTask;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.quest.QuestSystem;
import com.dimalab.storymodengine.common.scripting.ast.*;
import com.dimalab.storymodengine.common.scripting.command.StoryCommandRegistry;
import com.dimalab.storymodengine.common.scripting.persistence.SmeValue;
import com.dimalab.storymodengine.common.scripting.persistence.StoryVariableStore;
import com.dimalab.storymodengine.common.scripting.registry.EventNameRegistry;
import com.dimalab.storymodengine.common.scripting.registry.ScriptingRegistryFacade;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

public final class SequenceCompiler {

    private final ExprCompiler exprCompiler;
    private final EffectCompiler effectCompiler;

    public SequenceCompiler(CompileContext ctx) {
        this.exprCompiler = new ExprCompiler(ctx);
        this.effectCompiler = new EffectCompiler(ctx);
    }

    public Flow compile(List<StmtNode> stmts) {
        List<Flow> steps = new ArrayList<>(stmts.size());
        for (StmtNode stmt : stmts) {
            steps.add(Flow.labeled(where(stmt), compileOne(stmt)));
        }
        return Flow.sequence(steps.toArray(new Flow[0]));
    }

    static String where(StmtNode stmt) {
        SourcePos pos = stmt.pos();
        String at = pos == null ? "?" : pos.file() + ":" + pos.line();
        return at + " (" + describe(stmt) + ")";
    }

    private static String describe(StmtNode stmt) {
        if (stmt instanceof ActionCallStmtNode call) return call.commandName();
        if (stmt instanceof CallStmtNode call) return "call " + call.sequenceId();
        if (stmt instanceof IfStmtNode) return "if";
        if (stmt instanceof WhileStmtNode) return "while";
        if (stmt instanceof RepeatStmtNode) return "repeat";
        if (stmt instanceof WaitStmtNode) return "wait";
        if (stmt instanceof WaitUntilStmtNode) return "wait until";
        if (stmt instanceof WaitEventStmtNode event) return "wait event " + event.eventName();
        if (stmt instanceof StartDialogueStmtNode dialogue) return "start dialogue " + dialogue.dialogueId();
        if (stmt instanceof StartQuestStmtNode quest) return "start quest " + quest.questId();
        if (stmt instanceof PlayCinematicStmtNode cinematic) return "play cinematic " + cinematic.cutsceneId();
        if (stmt instanceof JumpStmtNode jump) return "jump " + jump.targetId();
        if (stmt instanceof SetStmtNode set) return set.varName();
        if (stmt instanceof LetStmtNode let) return "let " + let.name();
        if (stmt instanceof ExprStmtNode expr) return expr.awaited() ? "await" : "call";
        String name = stmt.getClass().getSimpleName();
        return name.endsWith("StmtNode") ? name.substring(0, name.length() - "StmtNode".length()).toLowerCase(java.util.Locale.ROOT) : name;
    }

    private Flow compileOne(StmtNode stmt) {
        if (stmt instanceof WaitStmtNode w) {
            return Flow.wait(w.ticks());
        }
        if (stmt instanceof WaitEventStmtNode w) {
            return waitForNamedEvent(w.eventName());
        }
        if (stmt instanceof CallStmtNode c) {
            String id = c.sequenceId();
            return Flow.subFlow(Flow.lazy(() -> ScriptingRegistryFacade.sequence(id)));
        }
        if (stmt instanceof ReturnStmtNode) {
            return Flow.actionResult(fc -> false);
        }
        if (stmt instanceof EndStmtNode) {
            return Flow.action(fc -> {
            });
        }
        if (stmt instanceof IfStmtNode ifStmt) {
            return compileIf(ifStmt);
        }
        if (stmt instanceof WhileStmtNode loop) {
            return Flow.loop(exprCompiler.compileBoolean(loop.cond()), compile(loop.body()));
        }
        if (stmt instanceof RepeatStmtNode loop) {
            Evaluator<Object> count = exprCompiler.compileValue(loop.count());
            return Flow.repeat(fc -> SmeValues.toLong(count.evaluate(fc)), compile(loop.body()));
        }
        if (stmt instanceof WaitUntilStmtNode until) {
            return Flow.waitUntil(exprCompiler.compileBoolean(until.cond()));
        }
        if (stmt instanceof ExprStmtNode exprStmt && exprStmt.awaited()) {
            Evaluator<Object> value = exprCompiler.compileValue(exprStmt.expr());
            return Flow.task(() -> new Task() {
                private Task inner;
                private boolean started;

                @Override
                public Result tick(FlowContext context) {
                    if (!started) {
                        started = true;
                        if (value.evaluate(context) instanceof Task task) {
                            inner = task;
                        }
                    }
                    return inner == null ? Result.SUCCESS : inner.tick(context);
                }

                @Override
                public void cancel(FlowContext context) {
                    if (inner != null) {
                        inner.cancel(context);
                    }
                }
            });
        }
        if (stmt instanceof RaycastIfStmtNode r) {
            Evaluator<Boolean> cond = RaycastCompiler.compileCondition(r);
            Flow thenFlow = compile(r.thenBlock());
            Flow elseFlow = compile(r.elseBlock());
            return Flow.branch(cond, thenFlow, elseFlow);
        }
        if (stmt instanceof JumpStmtNode j) {
            String id = j.targetId();
            return Flow.action(fc -> startById(fc, id));
        }
        if (stmt instanceof ActionCallStmtNode call) {
            Flow special = compileSpecialForm(call);
            if (special != null) {
                return special;
            }
        }
        Consumer<FlowContext> effect = effectCompiler.compile(List.of(stmt));
        return Flow.action(effect::accept);
    }

    private Flow compileSpecialForm(ActionCallStmtNode call) {
        return switch (call.commandName()) {
            case "npc_move_to" -> compileAwaitableMoveTo(call);
            case "npc_move_to_waypoint" -> compileAwaitableMoveToWaypoint(call);
            case "npc_break_block" -> compileAwaitableBreakBlock(call);
            case "find_nearest_entity" -> compileFindNearestEntity(call);
            case "await_entity" -> compileAwaitEntity(call);
            case "entity_get_data_string" -> compileEntityGetData(call, true);
            case "entity_get_data_int" -> compileEntityGetData(call, false);
            case "entity_get_or_set_data_string" -> compileEntityGetOrSetData(call);
            case "wait_persistent" -> compileWaitPersistent(call);
            default -> null;
        };
    }

    private Flow compileFindNearestEntity(ActionCallStmtNode call) {
        var handle = StoryCommandRegistry.get(call.commandName());
        if (handle == null) {
            return null;
        }
        List<Object> coerced = ActionCallCompiler.coerceArgs(call, handle);
        String resultVar = (String) coerced.get(0);
        String entityTypeId = (String) coerced.get(1);
        double radius = (Double) coerced.get(2);
        return Flow.action(fc -> {
            EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(parseId(entityTypeId));
            UUID found = type != null
                    ? EntitySearch.findNearest(fc.player().serverLevel(), fc.player().position(), type, radius)
                    : null;
            StoryVariableStore.set(fc.player(), resultVar, SmeValue.ofString(found != null ? found.toString() : ""));
        });
    }

    private Flow compileAwaitEntity(ActionCallStmtNode call) {
        var handle = StoryCommandRegistry.get(call.commandName());
        if (handle == null) {
            return null;
        }
        List<Object> coerced = ActionCallCompiler.coerceArgs(call, handle);
        String targetVar = (String) coerced.get(0);
        int timeoutTicks = (Integer) coerced.get(1);
        return Flow.task(() -> new AwaitEntityTask(targetVar, timeoutTicks));
    }

    private Flow compileEntityGetData(ActionCallStmtNode call, boolean asString) {
        var handle = StoryCommandRegistry.get(call.commandName());
        if (handle == null) {
            return null;
        }
        List<Object> coerced = ActionCallCompiler.coerceArgs(call, handle);
        String resultVar = (String) coerced.get(0);
        String target = (String) coerced.get(1);
        String key = (String) coerced.get(2);
        return Flow.action(fc -> {
            Entity entity = EntityTargeting.resolve(fc.player().serverLevel(), target);
            CompoundTag tag = entity != null ? EntityDataAccess.tagContaining(entity, key) : null;
            if (asString) {
                StoryVariableStore.set(fc.player(), resultVar, SmeValue.ofString(tag != null ? tag.getString(key) : ""));
            } else {
                StoryVariableStore.set(fc.player(), resultVar, SmeValue.ofInt(tag != null ? tag.getInt(key) : 0));
            }
        });
    }

    private Flow compileEntityGetOrSetData(ActionCallStmtNode call) {
        var handle = StoryCommandRegistry.get(call.commandName());
        if (handle == null) {
            return null;
        }
        List<Object> coerced = ActionCallCompiler.coerceArgs(call, handle);
        String resultVar = (String) coerced.get(0);
        String target = (String) coerced.get(1);
        String key = (String) coerced.get(2);
        String defaultValue = (String) coerced.get(3);
        return Flow.action(fc -> {
            Entity entity = EntityTargeting.resolve(fc.player().serverLevel(), target);
            if (entity == null) {
                StoryVariableStore.set(fc.player(), resultVar, SmeValue.ofString(defaultValue));
                return;
            }
            CompoundTag existing = EntityDataAccess.tagContaining(entity, key);
            if (existing != null) {
                StoryVariableStore.set(fc.player(), resultVar, SmeValue.ofString(existing.getString(key)));
                return;
            }
            EntityDataAccess.tagFor(entity, "never").putString(key, defaultValue);
            EntityDataAccess.markAndSync(entity, "never");
            StoryVariableStore.set(fc.player(), resultVar, SmeValue.ofString(defaultValue));
        });
    }

    private Flow compileWaitPersistent(ActionCallStmtNode call) {
        var handle = StoryCommandRegistry.get(call.commandName());
        if (handle == null) {
            return null;
        }
        List<Object> coerced = ActionCallCompiler.coerceArgs(call, handle);
        String name = (String) coerced.get(0);
        int ticks = (Integer) coerced.get(1);
        return Flow.task(() -> new PersistentWaitTask(name, ticks));
    }

    private static ResourceLocation parseId(String raw) {
        return raw.contains(":") ? new ResourceLocation(raw) : new ResourceLocation("minecraft", raw);
    }

    private Flow compileAwaitableMoveTo(ActionCallStmtNode call) {
        var handle = StoryCommandRegistry.get(call.commandName());
        if (handle == null) {
            return null;
        }
        List<Object> coerced = ActionCallCompiler.coerceArgs(call, handle);
        String commandName = call.commandName();
        String npcName = (String) coerced.get(0);
        Vec3 target = new Vec3((double) coerced.get(1), (double) coerced.get(2), (double) coerced.get(3));

        Flow start = Flow.action(fc -> {
            StoryCommandRegistry.invoke(commandName, fc.player(), coerced);
            NpcEntity npc = NpcLookup.resolve(fc.player().serverLevel(), npcName);
            fc.setVariable(Scope.INSTANCE, NpcMoveToTask.GENERATION_KEY, npc != null ? npc.movementGeneration() : -1L);
        });
        return Flow.sequence(start, Flow.task(() -> new NpcMoveToTask(npcName, target)));
    }

    private Flow compileAwaitableMoveToWaypoint(ActionCallStmtNode call) {
        var handle = StoryCommandRegistry.get(call.commandName());
        if (handle == null) {
            return null;
        }
        List<Object> coerced = ActionCallCompiler.coerceArgs(call, handle);
        String commandName = call.commandName();
        String npcName = (String) coerced.get(0);
        String waypoint = (String) coerced.get(1);

        Flow start = Flow.action(fc -> {
            StoryCommandRegistry.invoke(commandName, fc.player(), coerced);
            NpcEntity npc = NpcLookup.resolve(fc.player().serverLevel(), npcName);
            fc.setVariable(Scope.INSTANCE, NpcMoveToTask.GENERATION_KEY, npc != null ? npc.movementGeneration() : -1L);
        });
        return Flow.sequence(start, Flow.task(() -> new NpcMoveToTask(npcName,
                com.dimalab.storymodengine.common.actor.ActorStoryCommands.waypointOrOrigin(waypoint))));
    }

    private Flow compileAwaitableBreakBlock(ActionCallStmtNode call) {
        var handle = StoryCommandRegistry.get(call.commandName());
        if (handle == null) {
            return null;
        }
        List<Object> coerced = ActionCallCompiler.coerceArgs(call, handle);
        String commandName = call.commandName();
        String npcName = (String) coerced.get(0);

        Flow start = Flow.action(fc -> {
            StoryCommandRegistry.invoke(commandName, fc.player(), coerced);
            NpcEntity npc = NpcLookup.resolve(fc.player().serverLevel(), npcName);
            fc.setVariable(Scope.INSTANCE, NpcMoveToTask.GENERATION_KEY, npc != null ? npc.movementGeneration() : -1L);
        });
        return Flow.sequence(start, Flow.task(() -> new NpcDestroyBlockTask(npcName)));
    }

    private Flow compileIf(IfStmtNode ifStmt) {
        Flow elseFlow = compile(ifStmt.elseBlock());
        for (int i = ifStmt.elseIfs().size() - 1; i >= 0; i--) {
            ElseIfBranch b = ifStmt.elseIfs().get(i);
            elseFlow = Flow.branch(exprCompiler.compileBoolean(b.cond()), compile(b.block()), elseFlow);
        }
        return Flow.branch(exprCompiler.compileBoolean(ifStmt.cond()), compile(ifStmt.thenBlock()), elseFlow);
    }

    @SuppressWarnings("unchecked")
    private static Flow waitForNamedEvent(String eventName) {
        Class<? extends Event> type = EventNameRegistry.classFor(eventName);
        Function<Event, net.minecraft.server.level.ServerPlayer> extractor = EventNameRegistry.playerExtractorFor(eventName);
        if (type == null) {
            EngineLog.channel("SME").error("wait event: unknown event name '{}' (should have failed validation)", eventName);
            return Flow.action(fc -> {
            });
        }
        return Flow.waitForEvent((Class<Event>) type, (FlowContext fc, Event e) -> {
            var player = extractor.apply(e);
            return player != null && player.equals(fc.player());
        });
    }

    private static void startById(FlowContext fc, String id) {
        var dialogue = ScriptingRegistryFacade.dialogue(id);
        if (dialogue != null) {
            DialogueSystem.start(fc.player(), dialogue);
            return;
        }
        if (ScriptingRegistryFacade.quest(id) != null) {
            QuestSystem.start(fc.player(), ScriptingRegistryFacade.storyId(id));
            return;
        }
        var cutscene = ScriptingRegistryFacade.cutscene(id);
        if (cutscene != null) {
            CinematicManager.play(fc.player(), cutscene, Map.of());
            return;
        }
        if (ScriptingRegistryFacade.sequence(id) != null) {
            FlowManager.start(ScriptingRegistryFacade.storyId(id), fc.player());
            return;
        }
        EngineLog.channel("SME").error("jump: '{}' does not match any dialogue, quest, cutscene, or sequence (should have failed validation)", id);
    }
}

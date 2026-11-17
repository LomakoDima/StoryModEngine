package com.dimalab.storymodengine.common.scripting.validation;

import com.dimalab.storymodengine.common.scripting.ast.*;
import com.dimalab.storymodengine.common.scripting.registry.EventNameRegistry;
import com.dimalab.storymodengine.common.scripting.registry.ScriptingRegistryFacade;
import com.dimalab.storymodengine.common.scripting.registry.SmeSourceRegistry;
import com.dimalab.storymodengine.common.scripting.registry.ZoneRegistry;
import com.dimalab.storymodengine.common.scripting.diagnostics.Severity;
import com.dimalab.storymodengine.common.scripting.diagnostics.SmeDiagnostic;
import net.minecraft.resources.ResourceLocation;

public final class ReferenceResolutionPass {

    private ReferenceResolutionPass() {
    }

    public static void run(ValidationContext ctx) {
        for (SmeNode decl : ctx.story().declarations()) {
            if (decl instanceof DialogueDeclNode d) {
                checkDialogue(ctx, d);
            } else if (decl instanceof QuestDeclNode q) {
                checkQuest(ctx, q);
            } else if (decl instanceof TriggerDeclNode t) {
                checkTrigger(ctx, t);
            } else if (decl instanceof SequenceDeclNode s) {
                StmtWalker.walk(s.body(), visitor(ctx));
            } else if (decl instanceof NpcDeclNode n) {
                for (NpcHandlerNode handler : n.handlers()) {
                    StmtWalker.walk(handler.body(), visitor(ctx));
                }
            } else if (decl instanceof ItemDeclNode i) {
                checkItem(ctx, i);
                i.handlers().values().forEach(body -> StmtWalker.walk(body, visitor(ctx)));
            }
        }
    }

    private static void checkItem(ValidationContext ctx, ItemDeclNode item) {
        ResourceLocation id = ResourceLocation.tryParse(item.id().contains(":") ? item.id() : "storymodengine:" + item.id());
        if (id == null) {
            ctx.error(item.pos(), "SME304", "Invalid item id '" + item.id() + "'");
            return;
        }
        boolean known;
        try {
            known = com.dimalab.storymodengine.common.item.ItemDefinitions.contains(id)
                    || net.minecraftforge.registries.ForgeRegistries.ITEMS.containsKey(id);
        } catch (RuntimeException | LinkageError e) {
            known = com.dimalab.storymodengine.common.item.ItemDefinitions.contains(id);
        }
        if (!known) {
            ctx.warn(item.pos(), "SME304", "Item '" + id + "' is not defined — create it in the item editor (storymodengine/items/" + id.getPath() + ".json)");
        }
    }

    private static void checkDialogue(ValidationContext ctx, DialogueDeclNode d) {
        StmtWalker.Visitor dialogueVisitor = new StmtWalker.Visitor() {
            @Override
            public void visitStmt(StmtNode stmt) {
                if (stmt instanceof StartQuestStmtNode s) {
                    requireStoryRef(ctx, "quest", s.questId(), s.pos());
                } else if (stmt instanceof StartDialogueStmtNode s) {
                    requireStoryRef(ctx, "dialogue", s.dialogueId(), s.pos());
                } else if (stmt instanceof PlayCinematicStmtNode s) {
                    requireStoryRef(ctx, "cutscene", s.cutsceneId(), s.pos());
                } else if (stmt instanceof JumpStmtNode j) {
                    checkDialogueLocalTarget(ctx, d, j.targetId(), j.pos());
                } else if (stmt instanceof WaitStmtNode || stmt instanceof WaitEventStmtNode
                        || stmt instanceof CallStmtNode || stmt instanceof ReturnStmtNode
                        || stmt instanceof WaitUntilStmtNode || (stmt instanceof ExprStmtNode e && e.awaited())) {
                    ctx.error(stmt.pos(), "SME305", "wait / await / call / return cannot be used inside a dialogue — "
                            + "it runs in one step. Move the waiting part into a sequence and start it after the dialogue");
                }
            }
        };
        for (DialogueNodeNode node : d.nodes()) {
            for (DialogueEntryNode entry : node.entries()) {
                if (entry instanceof ActionEntryNode a) {
                    StmtWalker.walk(a.body(), dialogueVisitor);
                } else if (entry instanceof JumpEntryNode j) {
                    checkDialogueLocalTarget(ctx, d, j.targetNodeId(), j.pos());
                } else if (entry instanceof ChoiceGroupNode group) {
                    for (ChoiceNode choice : group.options()) {
                        StmtWalker.walk(choice.body(), dialogueVisitor);
                    }
                }
            }
        }
    }

    private static void checkDialogueLocalTarget(ValidationContext ctx, DialogueDeclNode d, String targetId, SourcePos pos) {
        boolean found = d.nodes().stream().anyMatch(n -> n.nodeId().equals(targetId));
        if (!found) {
            ctx.error(pos, "SME300", "Dialogue '" + d.id() + "' has no node named '" + targetId + "'");
        }
    }

    private static void checkQuest(ValidationContext ctx, QuestDeclNode q) {
        for (String prereq : q.prerequisites()) {
            requireStoryRef(ctx, "quest", prereq, q.pos());
        }
        for (ObjectiveNode obj : q.objectives()) {
            if (obj.kind().equals("dialogue")) {
                requireStoryRef(ctx, "dialogue", obj.targetId(), obj.pos());
            } else if (obj.kind().equals("quest")) {
                requireStoryRef(ctx, "quest", obj.targetId(), obj.pos());
            }
        }
        for (RewardNode reward : q.rewards()) {
            if (reward instanceof UnlockQuestRewardNode u) {
                requireStoryRef(ctx, "quest", u.questId(), u.pos());
            }
        }
    }

    private static void checkTrigger(ValidationContext ctx, TriggerDeclNode t) {
        if (t.when() instanceof WhenEntersNode w) {
            if (ZoneRegistry.get(w.zoneName()) == null) {
                SmeDiagnostic warning = new SmeDiagnostic(Severity.WARNING, w.pos(), "SME302", "Zone '" + w.zoneName() + "' is not registered yet — place a Zone actor with this name in the editor or register it via ZoneRegistry.register(...)");
                if (ZoneRegistry.worldZonesReady()) {
                    ctx.diagnostics().add(warning);
                } else {
                    PendingZoneChecks.add(ctx.file(), w.zoneName(), warning);
                }
            }
        } else if (t.when() instanceof WhenEventNode e) {
            checkEventName(ctx, e.eventName(), e.pos());
        }
        StmtWalker.walk(t.runBody(), visitor(ctx));
    }

    private static void checkEventName(ValidationContext ctx, String name, SourcePos pos) {
        if (!EventNameRegistry.isKnown(name)) {
            ctx.error(pos, "SME302", "Unknown event name '" + name + "' — register it via EventNameRegistry.register(...)");
        }
    }

    private static void requireStoryRef(ValidationContext ctx, String kind, String id, SourcePos pos) {
        ResourceLocation rl = ScriptingRegistryFacade.storyId(id);
        boolean declaredThisBatch = SmeSourceRegistry.isDeclared(kind, rl);
        boolean liveRegistered = switch (kind) {
            case "dialogue" -> ScriptingRegistryFacade.dialogue(id) != null;
            case "quest" -> ScriptingRegistryFacade.quest(id) != null;
            case "cutscene" -> ScriptingRegistryFacade.cutscene(id) != null;
            case "trigger" -> ScriptingRegistryFacade.trigger(id) != null;
            case "sequence" -> ScriptingRegistryFacade.sequence(id) != null;
            default -> false;
        };
        if (!declaredThisBatch && !liveRegistered) {
            ctx.error(pos, "SME303", "Unknown " + kind + " '" + id + "'");
        }
    }

    private static StmtWalker.Visitor visitor(ValidationContext ctx) {
        return new StmtWalker.Visitor() {
            @Override
            public void visitStmt(StmtNode stmt) {
                if (stmt instanceof StartQuestStmtNode s) {
                    requireStoryRef(ctx, "quest", s.questId(), s.pos());
                } else if (stmt instanceof StartDialogueStmtNode s) {
                    requireStoryRef(ctx, "dialogue", s.dialogueId(), s.pos());
                } else if (stmt instanceof PlayCinematicStmtNode s) {
                    requireStoryRef(ctx, "cutscene", s.cutsceneId(), s.pos());
                } else if (stmt instanceof CallStmtNode c) {
                    requireStoryRef(ctx, "sequence", c.sequenceId(), c.pos());
                } else if (stmt instanceof WaitEventStmtNode w) {
                    checkEventName(ctx, w.eventName(), w.pos());
                } else if (stmt instanceof JumpStmtNode j) {
                    requireCrossKindRef(ctx, j.targetId(), j.pos());
                }
            }
        };
    }

    private static void requireCrossKindRef(ValidationContext ctx, String id, SourcePos pos) {
        ResourceLocation rl = ScriptingRegistryFacade.storyId(id);
        for (String kind : new String[]{"dialogue", "quest", "cutscene", "sequence"}) {
            if (SmeSourceRegistry.isDeclared(kind, rl)) {
                return;
            }
        }
        if (ScriptingRegistryFacade.dialogue(id) != null || ScriptingRegistryFacade.quest(id) != null
                || ScriptingRegistryFacade.cutscene(id) != null || ScriptingRegistryFacade.sequence(id) != null) {
            return;
        }
        ctx.error(pos, "SME304", "'jump " + id + "' does not match any dialogue, quest, cutscene, or sequence id");
    }
}

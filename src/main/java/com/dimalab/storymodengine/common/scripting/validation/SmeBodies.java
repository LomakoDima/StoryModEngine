package com.dimalab.storymodengine.common.scripting.validation;

import com.dimalab.storymodengine.common.scripting.api.SmeApi;
import com.dimalab.storymodengine.common.scripting.api.SmeContext;
import com.dimalab.storymodengine.common.scripting.ast.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class SmeBodies {

    public static final String TRIGGER = "trigger";
    public static final String SEQUENCE = "sequence";
    public static final String NPC = "npc";
    public static final String ITEM = "item";
    public static final String DIALOGUE = "dialogue";

    public record Body(String kind, String event, List<StmtNode> stmts, List<ExprNode> conditions) {

        public Set<String> contextNames() {
            Set<String> names = new HashSet<>();
            names.add(SmeContext.PLAYER);
            names.add(SmeContext.WORLD);
            if (kind.equals(NPC)) {
                names.add(SmeContext.SELF);
                if (event.equals("hit") || event.equals("death")) {
                    names.add(SmeContext.ATTACKER);
                    names.add(SmeContext.TARGET);
                }
            } else if (kind.equals(ITEM)) {
                names.add(SmeContext.ITEM);
                names.add(SmeContext.TARGET);
            }
            return names;
        }

        public String typeOf(String contextName) {
            return switch (contextName) {
                case SmeContext.PLAYER -> SmeApi.PLAYER;
                case SmeContext.WORLD -> SmeApi.WORLD;
                case SmeContext.SELF -> kind.equals(NPC) ? SmeApi.NPC : null;
                case SmeContext.ITEM -> SmeApi.ITEM;
                case SmeContext.TARGET, SmeContext.ATTACKER -> SmeApi.ENTITY;
                default -> null;
            };
        }

        public Set<String> locals() {
            Set<String> names = new HashSet<>();
            StmtWalker.walk(stmts, new StmtWalker.Visitor() {
                @Override
                public void visitStmt(StmtNode stmt) {
                    if (stmt instanceof LetStmtNode let) {
                        names.add(let.name());
                    }
                }
            });
            return names;
        }
    }

    private SmeBodies() {
    }

    public static List<Body> of(StoryNode story) {
        List<Body> out = new ArrayList<>();
        for (SmeNode decl : story.declarations()) {
            if (decl instanceof TriggerDeclNode t) {
                out.add(new Body(TRIGGER, "", t.runBody(), List.of()));
            } else if (decl instanceof SequenceDeclNode s) {
                out.add(new Body(SEQUENCE, "", s.body(), List.of()));
            } else if (decl instanceof NpcDeclNode n) {
                for (NpcHandlerNode handler : n.handlers()) {
                    out.add(new Body(NPC, handler.event(), handler.body(), List.of()));
                }
            } else if (decl instanceof ItemDeclNode i) {
                for (Map.Entry<String, List<StmtNode>> handler : i.handlers().entrySet()) {
                    out.add(new Body(ITEM, handler.getKey(), handler.getValue(), List.of()));
                }
            } else if (decl instanceof DialogueDeclNode d) {
                for (DialogueNodeNode node : d.nodes()) {
                    for (DialogueEntryNode entry : node.entries()) {
                        if (entry instanceof LineEntryNode line) {
                            addText(out, line.pos(), line.text());
                        } else if (entry instanceof ActionEntryNode a) {
                            out.add(new Body(DIALOGUE, "", a.body(), List.of()));
                        } else if (entry instanceof GateEntryNode g) {
                            out.add(new Body(DIALOGUE, "", List.of(), List.of(g.condition())));
                        } else if (entry instanceof ChoiceGroupNode group) {
                            for (ChoiceNode choice : group.options()) {
                                addText(out, choice.pos(), choice.text());
                                out.add(new Body(DIALOGUE, "", choice.body(),
                                        choice.condition() == null ? List.of() : List.of(choice.condition())));
                            }
                        }
                    }
                }
            }
        }
        return out;
    }

    private static void addText(List<Body> out, SourcePos pos, String text) {
        ExprNode expr = com.dimalab.storymodengine.common.scripting.parser.SmeParser.interpolate(pos.file(), pos, text);
        if (!(expr instanceof LiteralExprNode)) {
            out.add(new Body(DIALOGUE, "", List.of(), List.of(expr)));
        }
    }

    public static void walk(Body body, StmtWalker.Visitor visitor) {
        for (ExprNode condition : body.conditions()) {
            StmtWalker.walkExpr(condition, visitor);
        }
        StmtWalker.walk(body.stmts(), visitor);
    }
}

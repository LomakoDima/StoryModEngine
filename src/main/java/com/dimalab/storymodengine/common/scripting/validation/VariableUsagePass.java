package com.dimalab.storymodengine.common.scripting.validation;

import com.dimalab.storymodengine.common.scripting.api.SmeApi;
import com.dimalab.storymodengine.common.scripting.api.SmeContext;
import com.dimalab.storymodengine.common.scripting.ast.*;

import java.util.List;
import java.util.Set;

public final class VariableUsagePass {

    private VariableUsagePass() {
    }

    public static void run(ValidationContext ctx) {
        for (SmeNode decl : ctx.story().declarations()) {
            if (decl instanceof VarDeclNode v) {
                declare(ctx, v);
            }
        }
        List<SmeBodies.Body> bodies = SmeBodies.of(ctx.story());
        for (SmeBodies.Body body : bodies) {
            StmtWalker.walk(body.stmts(), new StmtWalker.Visitor() {
                @Override
                public void visitStmt(StmtNode stmt) {
                    if (stmt instanceof VarDeclNode v) {
                        declare(ctx, v);
                    }
                }
            });
        }
        for (SmeBodies.Body body : bodies) {
            Set<String> locals = body.locals();
            Set<String> context = body.contextNames();
            SmeBodies.walk(body, new StmtWalker.Visitor() {
                @Override
                public void visitStmt(StmtNode stmt) {
                    if (stmt instanceof SetStmtNode set) {
                        checkSet(ctx, set, locals);
                    } else if (stmt instanceof LetStmtNode let) {
                        checkLet(ctx, let);
                    }
                }

                @Override
                public void visitExpr(ExprNode expr) {
                    if (expr instanceof VarRefExprNode ref) {
                        checkRead(ctx, ref, locals, context, body);
                    }
                }
            });
        }
    }

    private static void declare(ValidationContext ctx, VarDeclNode v) {
        if (ctx.varTypes().containsKey(v.name())) {
            ctx.error(v.pos(), "SME202", "Variable '" + v.name() + "' declared more than once");
            return;
        }
        ctx.varTypes().put(v.name(), v.initial().type());
        if (v.name().startsWith("player.") && SmeApi.find(SmeApi.PLAYER, v.name().substring(7)) != null) {
            ctx.warn(v.pos(), "SME208", "Variable '" + v.name() + "' hides the built-in player property of the same name — pick another name");
        }
    }

    private static void checkLet(ValidationContext ctx, LetStmtNode let) {
        if (SmeContext.isName(let.name())) {
            ctx.error(let.pos(), "SME207", "'" + let.name() + "' is a built-in name and cannot be used for 'let'");
        } else if (ctx.varTypes().containsKey(let.name())) {
            ctx.error(let.pos(), "SME207", "'let " + let.name() + "' has the same name as a story variable");
        }
    }

    private static void checkRead(ValidationContext ctx, VarRefExprNode ref, Set<String> locals, Set<String> context, SmeBodies.Body body) {
        String name = ref.dottedName();
        if (ctx.varTypes().containsKey(name)) {
            return;
        }
        int dot = name.indexOf('.');
        String head = dot < 0 ? name : name.substring(0, dot);
        if (locals.contains(head)) {
            return;
        }
        if (SmeContext.isName(head)) {
            if (!context.contains(head)) {
                ctx.error(ref.pos(), "SME206", "'" + head + "' is not available here — " + availability(head));
            }
            return;
        }
        if (name.indexOf(':') >= 0) {
            return;
        }
        ctx.error(ref.pos(), "SME203", "Unknown name '" + name + "' — declare it with 'var' (story variable) or 'let' (local value)");
    }

    private static String availability(String name) {
        return switch (name) {
            case SmeContext.SELF -> "it exists only inside an npc block";
            case SmeContext.ITEM -> "it exists only inside an item block";
            case SmeContext.ATTACKER -> "it exists only in npc 'on hit' and 'on death'";
            case SmeContext.TARGET -> "it exists only in item handlers and npc 'on hit' / 'on death'";
            default -> "it has no value in this block";
        };
    }

    private static void checkSet(ValidationContext ctx, SetStmtNode set, Set<String> locals) {
        var type = ctx.varTypes().get(set.varName());
        if (type == null) {
            if (set.varName().indexOf('.') < 0 && locals.contains(set.varName())) {
                return;
            }
            ctx.error(set.pos(), "SME204", "Assignment to unknown name '" + set.varName() + "' — declare it with 'var' or 'let' first");
            return;
        }
        if (set.op() != SetOp.ASSIGN && (type == SmeValueType.BOOL || type == SmeValueType.STRING)) {
            ctx.error(set.pos(), "SME205", "'+='/'-=' is not valid on " + type + " variable '" + set.varName() + "'");
        }
    }
}

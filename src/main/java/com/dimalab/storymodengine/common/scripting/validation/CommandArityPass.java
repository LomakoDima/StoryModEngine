package com.dimalab.storymodengine.common.scripting.validation;

import com.dimalab.storymodengine.common.scripting.api.SmeApi;
import com.dimalab.storymodengine.common.scripting.api.SmeContext;
import com.dimalab.storymodengine.common.scripting.ast.*;
import com.dimalab.storymodengine.common.scripting.command.ArgumentCoercion;
import com.dimalab.storymodengine.common.scripting.command.StoryCommandRegistry;

import java.util.List;
import java.util.Set;

public final class CommandArityPass {

    private CommandArityPass() {
    }

    public static void run(ValidationContext ctx) {
        for (SmeBodies.Body body : SmeBodies.of(ctx.story())) {
            Set<String> locals = body.locals();
            SmeBodies.walk(body, new StmtWalker.Visitor() {
                @Override
                public void visitStmt(StmtNode stmt) {
                    if (stmt instanceof ActionCallStmtNode call) {
                        check(ctx, call);
                    } else if (stmt instanceof ExprStmtNode exprStmt) {
                        checkStatement(ctx, body, locals, exprStmt);
                    }
                }

                @Override
                public void visitExpr(ExprNode expr) {
                    if (expr instanceof CallExprNode call) {
                        checkCall(ctx, body, locals, call);
                    } else if (expr instanceof MemberExprNode member) {
                        checkProperty(ctx, member.pos(), typeOf(ctx, body, locals, member.target()), member.name());
                    } else if (expr instanceof VarRefExprNode ref) {
                        checkChain(ctx, body, locals, ref);
                    }
                }
            });
        }
    }

    private static void check(ValidationContext ctx, ActionCallStmtNode call) {
        var handle = StoryCommandRegistry.get(call.commandName());
        if (handle == null) {
            ctx.error(call.pos(), "SME400", "Unknown story command '" + call.commandName() + "'");
            return;
        }
        List<Class<?>> paramTypes = handle.paramTypes();
        if (call.args().size() != paramTypes.size()) {
            ctx.error(call.pos(), "SME401", "'" + call.commandName() + "' expects " + paramTypes.size()
                    + " argument(s), found " + call.args().size());
            return;
        }
        for (int i = 0; i < paramTypes.size(); i++) {
            SmeValueType argType = literalType(ctx, call.args().get(i));
            if (argType != null && !ArgumentCoercion.isCoercible(argType, paramTypes.get(i))) {
                ctx.error(call.args().get(i).pos(), "SME402", "Argument " + (i + 1) + " to '" + call.commandName()
                        + "' must be " + paramTypes.get(i).getSimpleName() + ", found " + argType);
            }
        }
    }

    private static SmeValueType literalType(ValidationContext ctx, ExprNode expr) {
        if (expr instanceof LiteralExprNode lit) {
            return lit.type();
        }
        if (expr instanceof RefExprNode) {
            return SmeValueType.STRING;
        }
        if (expr instanceof VarRefExprNode ref) {
            return ctx.varTypes().get(ref.dottedName());
        }
        return null;
    }

    private static void checkStatement(ValidationContext ctx, SmeBodies.Body body, Set<String> locals, ExprStmtNode stmt) {
        if (!(stmt.expr() instanceof CallExprNode call)) {
            ctx.error(stmt.pos(), "SME405", "This line does nothing — expected a call such as player.give(\"emerald\", 1)");
            return;
        }
        if (!stmt.awaited()) {
            return;
        }
        if (body.kind().equals(SmeBodies.DIALOGUE)) {
            return;
        }
        SmeApi.Member member = resolve(ctx, body, locals, call);
        if (member != null && !member.awaitable()) {
            ctx.error(stmt.pos(), "SME404", "'" + call.name() + "' finishes immediately — remove 'await'");
        }
    }

    private static SmeApi.Member resolve(ValidationContext ctx, SmeBodies.Body body, Set<String> locals, CallExprNode call) {
        if (call.target() == null) {
            return SmeApi.global(call.name());
        }
        String type = typeOf(ctx, body, locals, call.target());
        return type == null ? null : SmeApi.find(type, call.name());
    }

    private static void checkCall(ValidationContext ctx, SmeBodies.Body body, Set<String> locals, CallExprNode call) {
        SmeApi.Member member;
        String label;
        if (call.target() == null) {
            member = SmeApi.global(call.name());
            label = call.name();
            if (member == null) {
                ctx.error(call.pos(), "SME400", "Unknown function '" + call.name() + "'");
                return;
            }
        } else {
            String type = typeOf(ctx, body, locals, call.target());
            if (type == null) {
                return;
            }
            member = SmeApi.find(type, call.name());
            label = type + "." + call.name();
            if (member == null) {
                ctx.error(call.pos(), "SME403", "'" + type + "' has no method '" + call.name() + "'");
                return;
            }
        }
        if (member.property()) {
            ctx.error(call.pos(), "SME403", "'" + label + "' is a property — write it without parentheses");
            return;
        }
        int expected = member.paramTypes().size();
        int min = call.args().size();
        int max = min;
        for (ExprNode arg : call.args()) {
            if (mayBePosition(ctx, body, locals, arg)) {
                max += 2;
            }
        }
        if (expected < min || expected > max) {
            ctx.error(call.pos(), "SME401", "'" + label + "' expects " + member.signature() + ", found " + call.args().size() + " argument(s)");
        }
    }

    private static boolean mayBePosition(ValidationContext ctx, SmeBodies.Body body, Set<String> locals, ExprNode arg) {
        if (arg instanceof LiteralExprNode || arg instanceof InterpExprNode || arg instanceof ArithExprNode
                || arg instanceof BinaryExprNode || arg instanceof UnaryExprNode) {
            return false;
        }
        if (arg instanceof VarRefExprNode ref && ctx.varTypes().containsKey(ref.dottedName())) {
            return false;
        }
        String type = typeOf(ctx, body, locals, arg);
        return type == null || type.equals(SmeApi.POS);
    }

    private static void checkChain(ValidationContext ctx, SmeBodies.Body body, Set<String> locals, VarRefExprNode ref) {
        String name = ref.dottedName();
        if (ctx.varTypes().containsKey(name) || name.indexOf('.') < 0) {
            return;
        }
        String[] parts = name.split("\\.");
        if (!SmeContext.isName(parts[0]) || locals.contains(parts[0])) {
            return;
        }
        String type = body.typeOf(parts[0]);
        for (int i = 1; i < parts.length && type != null; i++) {
            SmeApi.Member member = checkProperty(ctx, ref.pos(), type, parts[i]);
            type = member == null ? null : SmeApi.typeOfClass(member.returnType());
        }
    }

    private static SmeApi.Member checkProperty(ValidationContext ctx, SourcePos pos, String type, String name) {
        if (type == null) {
            return null;
        }
        SmeApi.Member member = SmeApi.find(type, name);
        if (member == null) {
            ctx.error(pos, "SME403", "'" + type + "' has no property '" + name + "'");
            return null;
        }
        if (!member.property()) {
            ctx.error(pos, "SME403", "'" + type + "." + name + "' is a method — call it with parentheses");
            return null;
        }
        return member;
    }

    static String typeOf(ValidationContext ctx, SmeBodies.Body body, Set<String> locals, ExprNode expr) {
        if (expr instanceof VarRefExprNode ref) {
            String name = ref.dottedName();
            if (ctx.varTypes().containsKey(name)) {
                return null;
            }
            String[] parts = name.split("\\.");
            if (locals.contains(parts[0]) || !SmeContext.isName(parts[0])) {
                return null;
            }
            String type = body.typeOf(parts[0]);
            for (int i = 1; i < parts.length && type != null; i++) {
                SmeApi.Member member = SmeApi.find(type, parts[i]);
                type = member == null ? null : SmeApi.typeOfClass(member.returnType());
            }
            return type;
        }
        if (expr instanceof MemberExprNode member) {
            String type = typeOf(ctx, body, locals, member.target());
            SmeApi.Member resolved = type == null ? null : SmeApi.find(type, member.name());
            return resolved == null ? null : SmeApi.typeOfClass(resolved.returnType());
        }
        if (expr instanceof CallExprNode call) {
            SmeApi.Member member = resolve(ctx, body, locals, call);
            return member == null ? null : SmeApi.typeOfClass(member.returnType());
        }
        return null;
    }
}

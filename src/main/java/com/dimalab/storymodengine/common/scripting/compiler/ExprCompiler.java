package com.dimalab.storymodengine.common.scripting.compiler;

import com.dimalab.storymodengine.api.flow.Evaluator;
import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.scripting.api.SmeApi;
import com.dimalab.storymodengine.common.scripting.api.SmeContext;
import com.dimalab.storymodengine.common.scripting.api.SmeValues;
import com.dimalab.storymodengine.common.scripting.ast.*;
import com.dimalab.storymodengine.common.scripting.persistence.StoryVariableStore;

import java.util.ArrayList;
import java.util.List;

public final class ExprCompiler {

    private final CompileContext ctx;

    public ExprCompiler(CompileContext ctx) {
        this.ctx = ctx;
    }

    public Evaluator<Boolean> compileBoolean(ExprNode expr) {
        if (expr instanceof LiteralExprNode lit && lit.type() == SmeValueType.BOOL) {
            boolean v = (Boolean) lit.value();
            return fc -> v;
        }
        if (expr instanceof VarRefExprNode ref && ctx.isVariable(ref.dottedName()) && ctx.typeOf(ref.dottedName()) == SmeValueType.BOOL) {
            String name = ref.dottedName();
            return fc -> StoryVariableStore.getBool(fc.player(), name);
        }
        if (expr instanceof UnaryExprNode u && u.op() == UnaryOp.NOT) {
            Evaluator<Boolean> inner = compileBoolean(u.operand());
            return fc -> !inner.evaluate(fc);
        }
        if (expr instanceof BinaryExprNode b) {
            if (b.op() == BinaryOp.AND) {
                Evaluator<Boolean> left = compileBoolean(b.left());
                Evaluator<Boolean> right = compileBoolean(b.right());
                return fc -> left.evaluate(fc) && right.evaluate(fc);
            }
            if (b.op() == BinaryOp.OR) {
                Evaluator<Boolean> left = compileBoolean(b.left());
                Evaluator<Boolean> right = compileBoolean(b.right());
                return fc -> left.evaluate(fc) || right.evaluate(fc);
            }
            Evaluator<Object> left = compileValue(b.left());
            Evaluator<Object> right = compileValue(b.right());
            BinaryOp op = b.op();
            return fc -> SmeValues.compare(left.evaluate(fc), right.evaluate(fc), op);
        }
        Evaluator<Object> value = compileValue(expr);
        return fc -> SmeValues.truthy(value.evaluate(fc));
    }

    public Evaluator<Object> compileValue(ExprNode expr) {
        if (expr instanceof LiteralExprNode lit) {
            Object v = lit.value();
            return fc -> v;
        }
        if (expr instanceof RefExprNode ref) {
            String literal = ref.id();
            return fc -> literal;
        }
        if (expr instanceof VarRefExprNode ref) {
            return compileName(ref.dottedName());
        }
        if (expr instanceof InterpExprNode interp) {
            List<Evaluator<Object>> parts = new ArrayList<>();
            for (ExprNode part : interp.parts()) {
                parts.add(compileValue(part));
            }
            return fc -> {
                StringBuilder out = new StringBuilder();
                for (Evaluator<Object> part : parts) {
                    out.append(SmeValues.text(part.evaluate(fc)));
                }
                return out.toString();
            };
        }
        if (expr instanceof ArithExprNode arith) {
            Evaluator<Object> left = compileValue(arith.left());
            Evaluator<Object> right = compileValue(arith.right());
            ArithOp op = arith.op();
            return fc -> SmeValues.arithmetic(op, left.evaluate(fc), right.evaluate(fc));
        }
        if (expr instanceof UnaryExprNode u && u.op() == UnaryOp.NEG) {
            Evaluator<Object> inner = compileValue(u.operand());
            return fc -> SmeValues.negate(inner.evaluate(fc));
        }
        if (expr instanceof MemberExprNode member) {
            return member(compileValue(member.target()), member.name());
        }
        if (expr instanceof CallExprNode call) {
            return compileCall(call);
        }
        if (expr instanceof UnaryExprNode || expr instanceof BinaryExprNode) {
            Evaluator<Boolean> bool = compileBoolean(expr);
            return fc -> bool.evaluate(fc);
        }
        EngineLog.channel("SME").warn("ExprCompiler: unsupported value expression {}", expr.getClass().getSimpleName());
        return fc -> null;
    }

    private Evaluator<Object> compileName(String dotted) {
        if (ctx.isVariable(dotted)) {
            SmeValueType type = ctx.typeOf(dotted);
            return fc -> StoryVariableStore.get(fc.player(), dotted, type).asObject();
        }
        String[] parts = dotted.split("\\.");
        String head = parts[0];
        if (parts.length == 1) {
            if (SmeContext.isName(head)) {
                return fc -> SmeContext.get(fc, head);
            }
            return fc -> SmeContext.local(fc, head);
        }
        if (!SmeContext.isName(head) && dotted.indexOf(':') >= 0) {
            return fc -> dotted;
        }
        Evaluator<Object> value = SmeContext.isName(head) ? fc -> SmeContext.get(fc, head) : fc -> SmeContext.local(fc, head);
        for (int i = 1; i < parts.length; i++) {
            value = member(value, parts[i]);
        }
        return value;
    }

    private static Evaluator<Object> member(Evaluator<Object> target, String name) {
        return fc -> {
            Object self = target.evaluate(fc);
            String type = SmeApi.typeOf(self);
            if (type == null) {
                return null;
            }
            SmeApi.Member member = SmeApi.find(type, name);
            if (member == null) {
                EngineLog.channel("SME").warn("'{}' has no property '{}'", type, name);
                return null;
            }
            return SmeApi.invoke(member, fc, self, List.of(), type + "." + name);
        };
    }

    private Evaluator<Object> compileCall(CallExprNode call) {
        List<Evaluator<Object>> args = new ArrayList<>(call.args().size());
        for (ExprNode arg : call.args()) {
            args.add(compileValue(arg));
        }
        String name = call.name();
        if (call.target() == null) {
            return fc -> {
                SmeApi.Member member = SmeApi.global(name);
                if (member == null) {
                    EngineLog.channel("SME").warn("unknown function '{}'", name);
                    return null;
                }
                return SmeApi.invoke(member, fc, null, evaluate(args, fc), name);
            };
        }
        Evaluator<Object> target = compileValue(call.target());
        return fc -> {
            Object self = target.evaluate(fc);
            String type = SmeApi.typeOf(self);
            if (type == null) {
                return null;
            }
            SmeApi.Member member = SmeApi.find(type, name);
            if (member == null) {
                EngineLog.channel("SME").warn("'{}' has no method '{}'", type, name);
                return null;
            }
            return SmeApi.invoke(member, fc, self, evaluate(args, fc), type + "." + name);
        };
    }

    private static List<Object> evaluate(List<Evaluator<Object>> args, FlowContext fc) {
        List<Object> values = new ArrayList<>(args.size());
        for (Evaluator<Object> arg : args) {
            values.add(arg.evaluate(fc));
        }
        return values;
    }
}

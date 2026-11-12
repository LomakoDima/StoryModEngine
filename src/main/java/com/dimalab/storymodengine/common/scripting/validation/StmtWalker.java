package com.dimalab.storymodengine.common.scripting.validation;

import com.dimalab.storymodengine.common.scripting.ast.*;

import java.util.List;

public final class StmtWalker {

    private StmtWalker() {
    }

    public interface Visitor {
        default void visitStmt(StmtNode stmt) {
        }

        default void visitExpr(ExprNode expr) {
        }
    }

    public static void walk(List<StmtNode> stmts, Visitor visitor) {
        for (StmtNode stmt : stmts) {
            visitor.visitStmt(stmt);
            if (stmt instanceof SetStmtNode s) {
                walkExpr(s.value(), visitor);
            } else if (stmt instanceof VarDeclNode v) {
                walkExpr(v.initial(), visitor);
            } else if (stmt instanceof LetStmtNode l) {
                walkExpr(l.value(), visitor);
            } else if (stmt instanceof ExprStmtNode e) {
                walkExpr(e.expr(), visitor);
            } else if (stmt instanceof WaitUntilStmtNode w) {
                walkExpr(w.cond(), visitor);
            } else if (stmt instanceof WhileStmtNode w) {
                walkExpr(w.cond(), visitor);
                walk(w.body(), visitor);
            } else if (stmt instanceof RepeatStmtNode r) {
                walkExpr(r.count(), visitor);
                walk(r.body(), visitor);
            } else if (stmt instanceof IfStmtNode i) {
                walkExpr(i.cond(), visitor);
                walk(i.thenBlock(), visitor);
                for (ElseIfBranch b : i.elseIfs()) {
                    walkExpr(b.cond(), visitor);
                    walk(b.block(), visitor);
                }
                walk(i.elseBlock(), visitor);
            } else if (stmt instanceof RaycastIfStmtNode r) {
                walk(r.thenBlock(), visitor);
                walk(r.elseBlock(), visitor);
            } else if (stmt instanceof CallStmtNode c) {
                c.args().forEach(a -> walkExpr(a, visitor));
            } else if (stmt instanceof ActionCallStmtNode a) {
                a.args().forEach(arg -> walkExpr(arg, visitor));
            }
        }
    }

    public static void walkExpr(ExprNode expr, Visitor visitor) {
        if (expr == null) {
            return;
        }
        visitor.visitExpr(expr);
        if (expr instanceof UnaryExprNode u) {
            walkExpr(u.operand(), visitor);
        } else if (expr instanceof BinaryExprNode b) {
            walkExpr(b.left(), visitor);
            walkExpr(b.right(), visitor);
        } else if (expr instanceof ArithExprNode a) {
            walkExpr(a.left(), visitor);
            walkExpr(a.right(), visitor);
        } else if (expr instanceof MemberExprNode m) {
            walkExpr(m.target(), visitor);
        } else if (expr instanceof CallExprNode c) {
            walkExpr(c.target(), visitor);
            c.args().forEach(arg -> walkExpr(arg, visitor));
        } else if (expr instanceof InterpExprNode i) {
            i.parts().forEach(part -> walkExpr(part, visitor));
        }
    }
}

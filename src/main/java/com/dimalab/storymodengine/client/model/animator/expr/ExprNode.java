package com.dimalab.storymodengine.client.model.animator.expr;

import java.util.List;

sealed interface ExprNode {

    record NumberLiteral(float value) implements ExprNode {
    }

    record NamespaceAccess(String namespace, String key) implements ExprNode {
    }

    record Unary(char op, ExprNode operand) implements ExprNode {
    }

    record Binary(String op, ExprNode left, ExprNode right) implements ExprNode {
    }

    record Ternary(ExprNode condition, ExprNode ifTrue, ExprNode ifFalse) implements ExprNode {
    }

    record FunctionCall(String name, List<ExprNode> args) implements ExprNode {
    }
}

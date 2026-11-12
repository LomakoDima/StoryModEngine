package com.dimalab.storymodengine.common.scripting.ast;

public record ArithExprNode(SourcePos pos, ArithOp op, ExprNode left, ExprNode right) implements ExprNode {
}

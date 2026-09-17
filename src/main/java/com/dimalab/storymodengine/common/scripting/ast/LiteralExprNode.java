package com.dimalab.storymodengine.common.scripting.ast;

public record LiteralExprNode(SourcePos pos, SmeValueType type, Object value) implements ExprNode {
}

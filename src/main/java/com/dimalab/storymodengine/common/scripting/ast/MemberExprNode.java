package com.dimalab.storymodengine.common.scripting.ast;

public record MemberExprNode(SourcePos pos, ExprNode target, String name) implements ExprNode {
}

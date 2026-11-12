package com.dimalab.storymodengine.common.scripting.ast;

public record ExprStmtNode(SourcePos pos, ExprNode expr, boolean awaited) implements StmtNode {
}

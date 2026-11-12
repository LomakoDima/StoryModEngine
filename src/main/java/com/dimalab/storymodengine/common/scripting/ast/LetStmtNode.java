package com.dimalab.storymodengine.common.scripting.ast;

public record LetStmtNode(SourcePos pos, String name, ExprNode value) implements StmtNode {
}

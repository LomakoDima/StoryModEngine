package com.dimalab.storymodengine.common.scripting.ast;

public record SetStmtNode(SourcePos pos, String varName, SetOp op, ExprNode value) implements StmtNode {
}

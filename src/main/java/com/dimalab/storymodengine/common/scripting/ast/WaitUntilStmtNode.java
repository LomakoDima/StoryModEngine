package com.dimalab.storymodengine.common.scripting.ast;

public record WaitUntilStmtNode(SourcePos pos, ExprNode cond) implements StmtNode {
}

package com.dimalab.storymodengine.common.scripting.ast;

public record WaitStmtNode(SourcePos pos, int ticks) implements StmtNode {
}

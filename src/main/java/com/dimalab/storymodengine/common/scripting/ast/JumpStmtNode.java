package com.dimalab.storymodengine.common.scripting.ast;

public record JumpStmtNode(SourcePos pos, String targetId) implements StmtNode {
}

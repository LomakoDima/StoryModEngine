package com.dimalab.storymodengine.common.scripting.ast;

public record WaitEventStmtNode(SourcePos pos, String eventName) implements StmtNode {
}

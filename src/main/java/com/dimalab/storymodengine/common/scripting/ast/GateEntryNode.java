package com.dimalab.storymodengine.common.scripting.ast;

public record GateEntryNode(SourcePos pos, ExprNode condition) implements DialogueEntryNode {
}

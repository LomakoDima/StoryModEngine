package com.dimalab.storymodengine.common.scripting.ast;

public record JumpEntryNode(SourcePos pos, String targetNodeId) implements DialogueEntryNode {
}

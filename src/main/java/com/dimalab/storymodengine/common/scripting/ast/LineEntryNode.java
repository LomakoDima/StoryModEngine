package com.dimalab.storymodengine.common.scripting.ast;

public record LineEntryNode(SourcePos pos, String speaker, String text) implements DialogueEntryNode {
}

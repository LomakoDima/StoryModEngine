package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record DialogueNodeNode(SourcePos pos, String nodeId, List<DialogueEntryNode> entries) implements SmeNode {
}

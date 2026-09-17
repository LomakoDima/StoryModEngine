package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record DialogueDeclNode(SourcePos pos, String id, List<MetadataTag> tags, List<DialogueNodeNode> nodes) implements SmeNode {
}

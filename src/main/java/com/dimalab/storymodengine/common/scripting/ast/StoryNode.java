package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record StoryNode(SourcePos pos, String id, List<MetadataTag> tags, List<SmeNode> declarations) implements SmeNode {
}

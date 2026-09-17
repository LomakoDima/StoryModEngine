package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record SequenceDeclNode(SourcePos pos, String id, List<MetadataTag> tags, List<StmtNode> body) implements SmeNode {
}

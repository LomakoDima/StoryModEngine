package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;
import java.util.Map;

public record ItemDeclNode(SourcePos pos, String id, List<MetadataTag> tags, int cooldown, int tickInterval,
                           Map<String, List<StmtNode>> handlers) implements SmeNode {
}

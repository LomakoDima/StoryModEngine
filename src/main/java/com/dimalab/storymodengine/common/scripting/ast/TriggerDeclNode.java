package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record TriggerDeclNode(SourcePos pos, String id, List<MetadataTag> tags, TriggerConditionNode when, TriggerPolicyKind policy, boolean persistent, List<StmtNode> runBody) implements SmeNode {
}

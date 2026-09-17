package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record ChoiceGroupNode(SourcePos pos, List<ChoiceNode> options) implements DialogueEntryNode {
}

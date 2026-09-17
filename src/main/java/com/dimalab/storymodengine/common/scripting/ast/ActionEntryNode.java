package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record ActionEntryNode(SourcePos pos, List<StmtNode> body) implements DialogueEntryNode {
}

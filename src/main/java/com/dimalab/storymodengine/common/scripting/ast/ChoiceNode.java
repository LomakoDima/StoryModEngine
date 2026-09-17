package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record ChoiceNode(SourcePos pos, String text, ExprNode condition, List<StmtNode> body) implements SmeNode {
}

package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record RepeatStmtNode(SourcePos pos, ExprNode count, List<StmtNode> body) implements StmtNode {
}

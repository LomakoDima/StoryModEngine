package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record WhileStmtNode(SourcePos pos, ExprNode cond, List<StmtNode> body) implements StmtNode {
}

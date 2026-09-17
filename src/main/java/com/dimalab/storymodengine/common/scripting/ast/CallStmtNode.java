package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record CallStmtNode(SourcePos pos, String sequenceId, List<ExprNode> args) implements StmtNode {
}

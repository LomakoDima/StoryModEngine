package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record IfStmtNode(SourcePos pos, ExprNode cond, List<StmtNode> thenBlock, List<ElseIfBranch> elseIfs, List<StmtNode> elseBlock) implements StmtNode {
}

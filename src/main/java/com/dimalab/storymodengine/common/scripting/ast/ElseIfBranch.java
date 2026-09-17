package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record ElseIfBranch(ExprNode cond, List<StmtNode> block) {
}

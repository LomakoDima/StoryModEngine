package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record ActionCallStmtNode(SourcePos pos, String commandName, List<ExprNode> args) implements StmtNode {
}

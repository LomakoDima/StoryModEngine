package com.dimalab.storymodengine.common.scripting.ast;

public record VarDeclNode(SourcePos pos, String name, LiteralExprNode initial) implements StmtNode {
}

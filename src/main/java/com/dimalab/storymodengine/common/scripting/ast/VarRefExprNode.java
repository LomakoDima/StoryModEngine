package com.dimalab.storymodengine.common.scripting.ast;

public record VarRefExprNode(SourcePos pos, String dottedName) implements ExprNode {
}

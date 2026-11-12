package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record CallExprNode(SourcePos pos, ExprNode target, String name, List<ExprNode> args) implements ExprNode {
}

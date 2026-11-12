package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record InterpExprNode(SourcePos pos, List<ExprNode> parts) implements ExprNode {
}

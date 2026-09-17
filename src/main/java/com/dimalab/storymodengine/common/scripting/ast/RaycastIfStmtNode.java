package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record RaycastIfStmtNode(SourcePos pos, RaycastTarget target, int distance, boolean livingOnly, List<StmtNode> thenBlock, List<StmtNode> elseBlock) implements StmtNode {
}

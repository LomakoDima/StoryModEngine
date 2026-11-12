package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record NpcHandlerNode(SourcePos pos, String event, double radius, List<StmtNode> body) {
}

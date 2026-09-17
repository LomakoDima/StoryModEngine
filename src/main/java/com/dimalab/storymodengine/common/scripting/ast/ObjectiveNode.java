package com.dimalab.storymodengine.common.scripting.ast;

public record ObjectiveNode(SourcePos pos, String kind, String targetId, Integer count) implements SmeNode {
}

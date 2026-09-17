package com.dimalab.storymodengine.common.scripting.ast;

public record WhenEntersNode(SourcePos pos, String zoneName) implements TriggerConditionNode {
}

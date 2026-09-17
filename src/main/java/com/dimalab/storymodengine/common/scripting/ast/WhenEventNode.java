package com.dimalab.storymodengine.common.scripting.ast;

public record WhenEventNode(SourcePos pos, String eventName) implements TriggerConditionNode {
}

package com.dimalab.storymodengine.common.scripting.ast;

public record WhenTimeNode(SourcePos pos, int dayTime) implements TriggerConditionNode {
}

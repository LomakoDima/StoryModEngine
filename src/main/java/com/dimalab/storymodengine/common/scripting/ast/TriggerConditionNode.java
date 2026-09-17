package com.dimalab.storymodengine.common.scripting.ast;

public sealed interface TriggerConditionNode extends SmeNode
        permits WhenEntersNode, WhenTimeNode, WhenEventNode {
}

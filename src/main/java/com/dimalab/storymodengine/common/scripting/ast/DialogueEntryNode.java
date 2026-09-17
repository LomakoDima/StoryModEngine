package com.dimalab.storymodengine.common.scripting.ast;

public sealed interface DialogueEntryNode extends SmeNode
        permits LineEntryNode, ChoiceGroupNode, ActionEntryNode, GateEntryNode, JumpEntryNode, EndEntryNode {
}

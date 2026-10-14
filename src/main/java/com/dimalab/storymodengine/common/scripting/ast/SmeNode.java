package com.dimalab.storymodengine.common.scripting.ast;

public sealed interface SmeNode
        permits StoryNode, MetadataTag, StmtNode, ExprNode,
        DialogueDeclNode, DialogueNodeNode, DialogueEntryNode, ChoiceNode,
        QuestDeclNode, ObjectiveNode, RewardNode,
        TriggerDeclNode, TriggerConditionNode,
        SequenceDeclNode, IncludeNode, NpcDeclNode, ShopDeclNode, ContainerDeclNode, TradeDeclNode, ItemDeclNode {

    SourcePos pos();
}

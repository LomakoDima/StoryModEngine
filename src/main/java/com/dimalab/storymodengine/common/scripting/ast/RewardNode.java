package com.dimalab.storymodengine.common.scripting.ast;

public sealed interface RewardNode extends SmeNode
        permits ItemRewardNode, XpRewardNode, CommandRewardNode, UnlockQuestRewardNode {
}

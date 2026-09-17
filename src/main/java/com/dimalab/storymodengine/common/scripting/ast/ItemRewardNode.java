package com.dimalab.storymodengine.common.scripting.ast;

public record ItemRewardNode(SourcePos pos, String itemId, int count) implements RewardNode {
}

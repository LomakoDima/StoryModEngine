package com.dimalab.storymodengine.common.scripting.ast;

public record TradeOfferSpec(String costItemId, int costCount, String secondCostItemId, int secondCostCount,
                             String resultItemId, int resultCount, int maxUses) {
}

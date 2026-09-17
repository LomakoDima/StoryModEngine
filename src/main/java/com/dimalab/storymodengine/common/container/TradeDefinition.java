package com.dimalab.storymodengine.common.container;

import java.util.List;

public record TradeDefinition(String name, List<Offer> offers) {

    public record Offer(String costItemId, int costCount, String secondCostItemId, int secondCostCount,
                        String resultItemId, int resultCount, int maxUses) {

        public static final int UNLIMITED = Integer.MAX_VALUE;
    }
}

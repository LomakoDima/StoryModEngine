package com.dimalab.storymodengine.common.scripting.compiler;

import com.dimalab.storymodengine.common.container.TradeDefinition;
import com.dimalab.storymodengine.common.scripting.ast.TradeDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.TradeOfferSpec;

import java.util.ArrayList;
import java.util.List;

public final class SmeTradeCompiler {

    private SmeTradeCompiler() {
    }

    public static TradeDefinition compile(TradeDeclNode node) {
        List<TradeDefinition.Offer> offers = new ArrayList<>();
        for (TradeOfferSpec spec : node.offers()) {
            offers.add(new TradeDefinition.Offer(spec.costItemId(), spec.costCount(), spec.secondCostItemId(), spec.secondCostCount(),
                    spec.resultItemId(), spec.resultCount(), spec.maxUses()));
        }
        return new TradeDefinition(node.name(), List.copyOf(offers));
    }
}

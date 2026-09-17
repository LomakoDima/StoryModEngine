package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record TradeDeclNode(SourcePos pos, String name, List<MetadataTag> tags, List<TradeOfferSpec> offers) implements SmeNode {
}

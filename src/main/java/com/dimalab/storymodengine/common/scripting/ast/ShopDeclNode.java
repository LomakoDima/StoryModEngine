package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record ShopDeclNode(SourcePos pos, String name, List<MetadataTag> tags, String currencyItemId,
                            List<ShopItemSpec> items) implements SmeNode {
}

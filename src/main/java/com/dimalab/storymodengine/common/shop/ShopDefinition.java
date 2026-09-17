package com.dimalab.storymodengine.common.shop;

import java.util.List;

public record ShopDefinition(String name, String currencyItemId, List<ShopEntry> entries) {
}

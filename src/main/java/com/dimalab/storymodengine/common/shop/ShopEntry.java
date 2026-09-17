package com.dimalab.storymodengine.common.shop;

import org.jetbrains.annotations.Nullable;

public record ShopEntry(String itemId, int price, int count, @Nullable String category) {
}

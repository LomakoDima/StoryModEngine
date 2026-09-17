package com.dimalab.storymodengine.common.scripting.ast;

import org.jetbrains.annotations.Nullable;

public record ShopItemSpec(String itemId, int price, int count, @Nullable String category) {
}

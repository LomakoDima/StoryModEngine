package com.dimalab.storymodengine.common.content;

import net.minecraft.resources.ResourceLocation;

import java.util.function.Supplier;

public record ContentDescriptor<T>(ResourceLocation id, Class<T> contentType, Supplier<T> supplier) {
}

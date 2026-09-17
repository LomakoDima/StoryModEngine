package com.dimalab.storymodengine.api.model;

import net.minecraft.resources.ResourceLocation;

public final class ModelFormatException extends RuntimeException {

    private final ResourceLocation source;

    public ModelFormatException(ResourceLocation source, String message) {
        super(source + ": " + message);
        this.source = source;
    }

    public ModelFormatException(ResourceLocation source, String message, Throwable cause) {
        super(source + ": " + message, cause);
        this.source = source;
    }

    public ResourceLocation source() {
        return source;
    }
}

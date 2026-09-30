package com.dimalab.storymodengine.common.cinematic.json;

import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class CutsceneSources {

    private static final Map<ResourceLocation, JsonObject> SOURCES = new ConcurrentHashMap<>();

    private CutsceneSources() {
    }

    public static void replaceAll(Map<ResourceLocation, JsonObject> sources) {
        SOURCES.clear();
        SOURCES.putAll(sources);
    }

    public static void put(ResourceLocation id, JsonObject json) {
        SOURCES.put(id, json);
    }

    public static void remove(ResourceLocation id) {
        SOURCES.remove(id);
    }

    public static JsonObject get(ResourceLocation id) {
        return SOURCES.get(id);
    }

    public static Map<ResourceLocation, JsonObject> all() {
        return new LinkedHashMap<>(SOURCES);
    }
}

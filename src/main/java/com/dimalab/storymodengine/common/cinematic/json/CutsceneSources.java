package com.dimalab.storymodengine.common.cinematic.json;

import com.dimalab.storymodengine.common.cinematic.format.SmeCutsceneFile;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class CutsceneSources {

    private static final Map<ResourceLocation, JsonObject> SOURCES = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, List<ResourceLocation>> FILES = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, SmeCutsceneFile> CONTAINERS = new ConcurrentHashMap<>();

    private CutsceneSources() {
    }

    public static void replaceAll(Map<ResourceLocation, JsonObject> sources) {
        replaceAll(sources, Map.of(), Map.of());
    }

    public static void replaceAll(Map<ResourceLocation, JsonObject> sources,
                                  Map<ResourceLocation, List<ResourceLocation>> files,
                                  Map<ResourceLocation, SmeCutsceneFile> containers) {
        SOURCES.clear();
        SOURCES.putAll(sources);
        FILES.clear();
        FILES.putAll(files);
        CONTAINERS.clear();
        CONTAINERS.putAll(containers);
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

    public static void putFile(ResourceLocation file, List<ResourceLocation> ids, SmeCutsceneFile container) {
        FILES.put(file, List.copyOf(ids));
        if (container != null) {
            CONTAINERS.put(file, container);
        } else {
            CONTAINERS.remove(file);
        }
    }

    public static List<ResourceLocation> removeFile(ResourceLocation file) {
        CONTAINERS.remove(file);
        List<ResourceLocation> ids = FILES.remove(file);
        return ids == null ? List.of() : ids;
    }

    public static List<ResourceLocation> idsOf(ResourceLocation file) {
        return FILES.getOrDefault(file, List.of());
    }

    public static Map<ResourceLocation, List<ResourceLocation>> files() {
        return new LinkedHashMap<>(FILES);
    }

    public static SmeCutsceneFile container(ResourceLocation file) {
        return CONTAINERS.get(file);
    }

    public static ResourceLocation fileOf(ResourceLocation id) {
        for (Map.Entry<ResourceLocation, List<ResourceLocation>> entry : FILES.entrySet()) {
            if (entry.getValue().contains(id)) {
                return entry.getKey();
            }
        }
        return null;
    }
}

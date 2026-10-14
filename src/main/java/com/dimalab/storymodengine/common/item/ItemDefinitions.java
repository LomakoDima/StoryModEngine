package com.dimalab.storymodengine.common.item;

import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public final class ItemDefinitions {

    public static final String FOLDER = "storymodengine/items";

    private static final Map<ResourceLocation, ItemDefinition> DEFINITIONS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, String> REGISTERED = new ConcurrentHashMap<>();
    private static final AtomicInteger VERSION = new AtomicInteger();

    private ItemDefinitions() {
    }

    public static ItemDefinition get(ResourceLocation id) {
        return DEFINITIONS.get(id);
    }

    public static boolean contains(ResourceLocation id) {
        return DEFINITIONS.containsKey(id);
    }

    public static Collection<ItemDefinition> all() {
        return List.copyOf(DEFINITIONS.values());
    }

    public static void put(ItemDefinition definition) {
        DEFINITIONS.put(definition.id(), definition);
        VERSION.incrementAndGet();
    }

    public static void remove(ResourceLocation id) {
        if (DEFINITIONS.remove(id) != null) VERSION.incrementAndGet();
    }

    public static void replaceAll(Collection<ItemDefinition> definitions) {
        for (ItemDefinition definition : definitions) DEFINITIONS.put(definition.id(), definition);
        VERSION.incrementAndGet();
    }

    public static int version() {
        return VERSION.get();
    }

    static void markRegistered(ResourceLocation id, String kind) {
        REGISTERED.put(id, kind);
    }

    public static boolean isRegistered(ResourceLocation id) {
        return REGISTERED.containsKey(id);
    }

    public static String registeredKind(ResourceLocation id) {
        return REGISTERED.get(id);
    }

    public static Set<ResourceLocation> registeredIds() {
        return Set.copyOf(REGISTERED.keySet());
    }

    public static boolean needsRestart(ItemDefinition definition) {
        String kind = REGISTERED.get(definition.id());
        return kind == null || !kind.equals(definition.kind());
    }

    public static ResourceLocation fileId(ResourceLocation itemId) {
        return new ResourceLocation(itemId.getNamespace(), FOLDER + "/" + itemId.getPath() + ".json");
    }

    public static ResourceLocation itemIdOfFile(ResourceLocation fileId) {
        String path = fileId.getPath();
        if (!path.startsWith(FOLDER + "/") || !path.endsWith(".json")) return null;
        return ResourceLocation.tryBuild(fileId.getNamespace(), path.substring(FOLDER.length() + 1, path.length() - ".json".length()));
    }
}

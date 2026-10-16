package com.dimalab.storymodengine.common.entity.npc.template;

import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public final class NpcTemplates {

    public static final String FOLDER = "storymodengine/npcs";
    public static final String LOGIC_FOLDER = "storymodengine/stories/npcs";

    private static final Map<ResourceLocation, NpcTemplate> TEMPLATES = new ConcurrentHashMap<>();
    private static final AtomicInteger VERSION = new AtomicInteger();

    private NpcTemplates() {
    }

    public static NpcTemplate get(ResourceLocation id) {
        return id == null ? null : TEMPLATES.get(id);
    }

    public static NpcTemplate resolve(String name) {
        if (name == null || name.isBlank()) return null;
        if (name.contains(":")) return get(ResourceLocation.tryParse(name));
        NpcTemplate match = null;
        for (NpcTemplate template : TEMPLATES.values()) {
            if (!template.id().getPath().equals(name)) continue;
            if (match != null) return null;
            match = template;
        }
        return match;
    }

    public static Collection<NpcTemplate> all() {
        return List.copyOf(TEMPLATES.values());
    }

    public static void put(NpcTemplate template) {
        TEMPLATES.put(template.id(), template);
        VERSION.incrementAndGet();
    }

    public static void remove(ResourceLocation id) {
        if (TEMPLATES.remove(id) != null) VERSION.incrementAndGet();
    }

    public static void replaceAll(Collection<NpcTemplate> templates) {
        TEMPLATES.clear();
        for (NpcTemplate template : templates) TEMPLATES.put(template.id(), template);
        VERSION.incrementAndGet();
    }

    public static int version() {
        return VERSION.get();
    }

    public static ResourceLocation fileId(ResourceLocation templateId) {
        return new ResourceLocation(templateId.getNamespace(), FOLDER + "/" + templateId.getPath() + ".json");
    }

    public static ResourceLocation logicFileId(ResourceLocation templateId) {
        return new ResourceLocation(templateId.getNamespace(), LOGIC_FOLDER + "/" + templateId.getPath() + ".sme");
    }

    public static ResourceLocation idOfFile(ResourceLocation fileId) {
        String path = fileId.getPath();
        if (!path.startsWith(FOLDER + "/") || !path.endsWith(".json")) return null;
        return ResourceLocation.tryBuild(fileId.getNamespace(), path.substring(FOLDER.length() + 1, path.length() - ".json".length()));
    }
}

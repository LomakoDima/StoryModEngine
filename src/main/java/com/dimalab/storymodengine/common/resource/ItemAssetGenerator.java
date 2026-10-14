package com.dimalab.storymodengine.common.resource;

import com.dimalab.storymodengine.common.item.ItemDefinition;
import com.dimalab.storymodengine.common.item.ItemDefinitions;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

public final class ItemAssetGenerator {

    private static final List<String> LANGUAGES = List.of("en_us", "ru_ru");

    private ItemAssetGenerator() {
    }

    public static void addTo(Map<ResourceLocation, byte[]> resources) {
        for (ItemDefinition definition : ItemDefinitions.all()) {
            ResourceLocation id = definition.id();
            resources.put(new ResourceLocation(id.getNamespace(), "models/item/" + id.getPath() + ".json"), bytes(model(definition)));
            String key = "item." + id.getNamespace() + "." + id.getPath().replace('/', '.');
            for (String language : LANGUAGES) {
                ResourceLocation langId = new ResourceLocation(id.getNamespace(), "lang/" + language + ".json");
                JsonObject lang = read(resources.get(langId));
                lang.addProperty(key, definition.name());
                resources.put(langId, bytes(lang));
            }
        }
    }

    public static JsonObject model(ItemDefinition definition) {
        JsonObject root = new JsonObject();
        if (definition.usesModel()) {
            root.addProperty("parent", "minecraft:builtin/entity");
            root.addProperty("gui_light", "side");
            return root;
        }
        root.addProperty("parent", definition.handheld() ? "minecraft:item/handheld" : "minecraft:item/generated");
        JsonObject textures = new JsonObject();
        String icon = definition.icon() == null || definition.icon().isEmpty()
                ? definition.id().getNamespace() + ":item/" + definition.id().getPath()
                : definition.icon();
        textures.addProperty("layer0", icon);
        root.add("textures", textures);
        return root;
    }

    private static JsonObject read(byte[] existing) {
        if (existing == null) return new JsonObject();
        try {
            return JsonParser.parseString(new String(existing, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            return new JsonObject();
        }
    }

    private static byte[] bytes(JsonObject json) {
        return json.toString().getBytes(StandardCharsets.UTF_8);
    }
}

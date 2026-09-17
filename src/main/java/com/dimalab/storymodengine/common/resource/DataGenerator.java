package com.dimalab.storymodengine.common.resource;

import com.dimalab.storymodengine.common.content.ContentDescriptor;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.decoration.PaintingVariant;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class DataGenerator {

    private DataGenerator() {
    }

    static Map<ResourceLocation, byte[]> generate(String modId, List<ContentDescriptor<?>> discovered) {
        Map<ResourceLocation, byte[]> resources = new HashMap<>();

        JsonArray placeablePaintings = new JsonArray();
        for (ContentDescriptor<?> descriptor : discovered) {
            if (descriptor.id().getNamespace().equals(modId)
                    && PaintingVariant.class.isAssignableFrom(descriptor.contentType())) {
                placeablePaintings.add(descriptor.id().toString());
            }
        }
        if (placeablePaintings.size() > 0) {
            JsonObject tag = new JsonObject();
            tag.addProperty("replace", false);
            tag.add("values", placeablePaintings);
            resources.put(
                    ResourceLocation.fromNamespaceAndPath("minecraft", "tags/painting_variant/placeable.json"),
                    bytes(tag));
        }
        return resources;
    }

    private static byte[] bytes(JsonObject json) {
        return json.toString().getBytes(StandardCharsets.UTF_8);
    }
}

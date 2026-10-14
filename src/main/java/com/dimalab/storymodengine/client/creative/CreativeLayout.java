package com.dimalab.storymodengine.client.creative;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public record CreativeLayout(List<ResourceLocation> order, List<ResourceLocation> hidden, Map<ResourceLocation, List<CreativeTabDefinition.Entry>> additions) {

    public static final String PATH = "sme_creative/layout.json";
    public static final CreativeLayout EMPTY = new CreativeLayout(List.of(), List.of(), Map.of());

    public CreativeLayout {
        order = List.copyOf(order);
        hidden = List.copyOf(hidden);
        Map<ResourceLocation, List<CreativeTabDefinition.Entry>> copy = new LinkedHashMap<>();
        additions.forEach((key, value) -> {
            if (!value.isEmpty()) copy.put(key, List.copyOf(value));
        });
        additions = java.util.Collections.unmodifiableMap(copy);
    }

    public static ResourceLocation fileId(String namespace) {
        return new ResourceLocation(namespace, PATH);
    }

    public boolean isHidden(ResourceLocation id) {
        return hidden.contains(id);
    }

    public List<CreativeTabDefinition.Entry> additionsFor(ResourceLocation id) {
        return additions.getOrDefault(id, List.of());
    }

    public CreativeLayout mergedWith(CreativeLayout other) {
        List<ResourceLocation> mergedOrder = order.isEmpty() ? other.order : order;
        LinkedHashSet<ResourceLocation> mergedHidden = new LinkedHashSet<>(hidden);
        mergedHidden.addAll(other.hidden);
        Map<ResourceLocation, List<CreativeTabDefinition.Entry>> mergedAdditions = new LinkedHashMap<>();
        additions.forEach((key, value) -> mergedAdditions.put(key, new ArrayList<>(value)));
        other.additions.forEach((key, value) -> {
            List<CreativeTabDefinition.Entry> list = mergedAdditions.computeIfAbsent(key, k -> new ArrayList<>());
            for (CreativeTabDefinition.Entry entry : value) {
                if (!list.contains(entry)) list.add(entry);
            }
        });
        return new CreativeLayout(mergedOrder, new ArrayList<>(mergedHidden), mergedAdditions);
    }

    public JsonObject toJson() {
        JsonObject root = new JsonObject();
        JsonArray orderArray = new JsonArray();
        order.forEach(id -> orderArray.add(id.toString()));
        root.add("order", orderArray);
        JsonArray hiddenArray = new JsonArray();
        hidden.forEach(id -> hiddenArray.add(id.toString()));
        root.add("hidden", hiddenArray);
        JsonObject additionsObject = new JsonObject();
        additions.forEach((key, value) -> {
            JsonArray entries = new JsonArray();
            value.forEach(entry -> entries.add(entry.toJson()));
            additionsObject.add(key.toString(), entries);
        });
        root.add("additions", additionsObject);
        return root;
    }

    public String toPrettyJson() {
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(toJson());
    }

    public static CreativeLayout parse(String text) {
        return parse(JsonParser.parseString(text).getAsJsonObject());
    }

    public static CreativeLayout parse(JsonObject root) {
        List<ResourceLocation> order = ids(root, "order");
        List<ResourceLocation> hidden = ids(root, "hidden");
        Map<ResourceLocation, List<CreativeTabDefinition.Entry>> additions = new LinkedHashMap<>();
        if (root.has("additions")) {
            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("additions").entrySet()) {
                ResourceLocation id = ResourceLocation.tryParse(entry.getKey());
                if (id == null) continue;
                List<CreativeTabDefinition.Entry> list = new ArrayList<>();
                for (JsonElement element : entry.getValue().getAsJsonArray()) list.add(CreativeTabDefinition.Entry.parse(element));
                additions.put(id, list);
            }
        }
        return new CreativeLayout(order, hidden, additions);
    }

    private static List<ResourceLocation> ids(JsonObject root, String key) {
        List<ResourceLocation> out = new ArrayList<>();
        if (!root.has(key)) return out;
        for (JsonElement element : root.getAsJsonArray(key)) {
            ResourceLocation id = ResourceLocation.tryParse(element.getAsString());
            if (id != null && !out.contains(id)) out.add(id);
        }
        return out;
    }
}

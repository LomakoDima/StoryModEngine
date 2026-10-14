package com.dimalab.storymodengine.client.creative;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

public record CreativeTabDefinition(ResourceLocation id, String title, String iconItem, String iconTexture, List<Entry> items, List<Rule> rules) {

    public static final String FOLDER = "sme_creative/tabs";
    public static final String RULE_PROJECT_ITEMS = "project_items";
    public static final String RULE_NAMESPACE = "namespace";
    public static final String RULE_TAG = "tag";
    public static final List<String> RULE_TYPES = List.of(RULE_PROJECT_ITEMS, RULE_NAMESPACE, RULE_TAG);

    public CreativeTabDefinition {
        title = title == null ? "" : title;
        iconItem = iconItem == null ? "" : iconItem;
        iconTexture = iconTexture == null ? "" : iconTexture;
        items = List.copyOf(items);
        rules = List.copyOf(rules);
    }

    public record Entry(String id, String nbt) {

        public Entry {
            id = id == null ? "" : id;
            nbt = nbt == null ? "" : nbt;
        }

        public static Entry of(String id) {
            return new Entry(id, "");
        }

        public ItemStack toStack() {
            ResourceLocation location = ResourceLocation.tryParse(id);
            if (location == null) return null;
            Item item = ForgeRegistries.ITEMS.getValue(location);
            if (item == null || item == Items.AIR) return null;
            ItemStack stack = new ItemStack(item);
            if (!nbt.isBlank()) {
                try {
                    stack.setTag(TagParser.parseTag(nbt));
                } catch (Exception e) {
                    return stack;
                }
            }
            return stack;
        }

        JsonElement toJson() {
            if (nbt.isBlank()) return new com.google.gson.JsonPrimitive(id);
            JsonObject object = new JsonObject();
            object.addProperty("id", id);
            object.addProperty("nbt", nbt);
            return object;
        }

        static Entry parse(JsonElement element) {
            if (element.isJsonPrimitive()) return of(element.getAsString());
            JsonObject object = element.getAsJsonObject();
            return new Entry(string(object, "id"), string(object, "nbt"));
        }
    }

    public record Rule(String type, String value) {

        public Rule {
            type = type == null ? "" : type;
            value = value == null ? "" : value;
        }

        JsonObject toJson() {
            JsonObject object = new JsonObject();
            object.addProperty("type", type);
            if (!value.isBlank()) object.addProperty("value", value);
            return object;
        }
    }

    public static CreativeTabDefinition empty(ResourceLocation id) {
        return new CreativeTabDefinition(id, id.getPath(), "", "", List.of(), List.of());
    }

    public static ResourceLocation fileId(ResourceLocation tabId) {
        return new ResourceLocation(tabId.getNamespace(), FOLDER + "/" + tabId.getPath() + ".json");
    }

    public static ResourceLocation tabIdOfFile(ResourceLocation fileId) {
        String path = fileId.getPath();
        if (!path.startsWith(FOLDER + "/") || !path.endsWith(".json")) return null;
        return ResourceLocation.tryParse(fileId.getNamespace() + ":" + path.substring(FOLDER.length() + 1, path.length() - 5));
    }

    public boolean usesTexture() {
        return !iconTexture.isBlank();
    }

    public CreativeTabDefinition withId(ResourceLocation next) {
        return new CreativeTabDefinition(next, title, iconItem, iconTexture, items, rules);
    }

    public JsonObject toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("title", title);
        if (!iconItem.isBlank() || !iconTexture.isBlank()) {
            JsonObject icon = new JsonObject();
            if (!iconTexture.isBlank()) icon.addProperty("texture", iconTexture);
            else icon.addProperty("item", iconItem);
            root.add("icon", icon);
        }
        JsonArray entries = new JsonArray();
        items.forEach(entry -> entries.add(entry.toJson()));
        root.add("items", entries);
        JsonArray ruleArray = new JsonArray();
        rules.forEach(rule -> ruleArray.add(rule.toJson()));
        root.add("rules", ruleArray);
        return root;
    }

    public String toPrettyJson() {
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(toJson());
    }

    public static CreativeTabDefinition parse(ResourceLocation id, String text) {
        return parse(id, JsonParser.parseString(text).getAsJsonObject());
    }

    public static CreativeTabDefinition parse(ResourceLocation id, JsonObject root) {
        String iconItem = "";
        String iconTexture = "";
        if (root.has("icon")) {
            JsonElement icon = root.get("icon");
            if (icon.isJsonPrimitive()) {
                iconItem = icon.getAsString();
            } else {
                iconItem = string(icon.getAsJsonObject(), "item");
                iconTexture = string(icon.getAsJsonObject(), "texture");
            }
        }
        List<Entry> items = new ArrayList<>();
        if (root.has("items")) {
            for (JsonElement element : root.getAsJsonArray("items")) items.add(Entry.parse(element));
        }
        List<Rule> rules = new ArrayList<>();
        if (root.has("rules")) {
            for (JsonElement element : root.getAsJsonArray("rules")) {
                JsonObject rule = element.getAsJsonObject();
                rules.add(new Rule(string(rule, "type"), string(rule, "value")));
            }
        }
        return new CreativeTabDefinition(id, string(root, "title"), iconItem, iconTexture, items, rules);
    }

    static String string(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element == null || element.isJsonNull() ? "" : element.getAsString();
    }
}

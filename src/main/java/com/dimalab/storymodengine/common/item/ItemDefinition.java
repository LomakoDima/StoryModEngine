package com.dimalab.storymodengine.common.item;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public record ItemDefinition(
        ResourceLocation id,
        String kind,
        String name,
        List<String> description,
        String rarity,
        int stack,
        boolean foil,
        boolean fireResistant,
        String icon,
        String model,
        boolean handheld,
        Map<String, Display> display,
        Weapon weapon,
        int durability,
        int enchantability,
        Tool tool,
        Food food,
        Armor armor) {

    public static final String KIND_ITEM = "item";
    public static final List<String> KINDS = List.of(KIND_ITEM, "armor_head", "armor_chest", "armor_legs", "armor_feet");
    public static final List<String> RARITIES = List.of("common", "uncommon", "rare", "epic");
    public static final List<String> CONTEXTS = List.of("gui", "ground", "fixed", "third_person", "first_person", "head");
    public static final List<String> TOOL_TYPES = List.of("pickaxe", "axe", "shovel", "hoe", "sword");
    public static final List<String> TIERS = List.of("wood", "stone", "iron", "gold", "diamond", "netherite");

    public record Display(float[] offset, float[] rotation, float[] scale) {
        public static final Display IDENTITY = new Display(new float[]{0, 0, 0}, new float[]{0, 0, 0}, new float[]{1, 1, 1});
    }

    public record Weapon(float damage, float speed) {
    }

    public record Tool(List<String> types, String tier, float speed) {
    }

    public record FoodEffect(String effect, int seconds, int amplifier, float chance) {
    }

    public record Food(int nutrition, float saturation, boolean always, boolean fast, boolean drink, List<FoodEffect> effects) {
    }

    public record Armor(int defense, float toughness, float knockbackResistance, String texture) {
    }

    public boolean isArmor() {
        return kind.startsWith("armor_");
    }

    public String armorSlot() {
        return isArmor() ? kind.substring("armor_".length()) : "";
    }

    public boolean usesModel() {
        return model != null && !model.isEmpty();
    }

    public int maxStack() {
        return durability > 0 ? 1 : Math.max(1, Math.min(64, stack));
    }

    public Display displayFor(String context) {
        Display value = display.get(context);
        return value != null ? value : Display.IDENTITY;
    }

    public static ItemDefinition empty(ResourceLocation id, String kind) {
        String safeKind = KINDS.contains(kind) ? kind : KIND_ITEM;
        Armor armor = safeKind.startsWith("armor_") ? new Armor(2, 0f, 0f, id.getNamespace() + ":" + id.getPath()) : null;
        return new ItemDefinition(id, safeKind, titleCase(id.getPath()), List.of(), "common", armor != null ? 1 : 64, false, false,
                id.getNamespace() + ":item/" + id.getPath(), "", true, Map.of(), null, armor != null ? 165 : 0, armor != null ? 9 : 0,
                null, null, armor);
    }

    public static ItemDefinition parse(ResourceLocation id, JsonObject json) {
        String kind = string(json, "kind", KIND_ITEM).toLowerCase(Locale.ROOT);
        if (!KINDS.contains(kind)) kind = KIND_ITEM;
        List<String> description = new ArrayList<>();
        JsonElement raw = json.get("description");
        if (raw != null && raw.isJsonArray()) {
            for (JsonElement line : raw.getAsJsonArray()) description.add(line.getAsString());
        } else if (raw != null && raw.isJsonPrimitive()) {
            for (String line : raw.getAsString().split("\n")) description.add(line);
        }
        Map<String, Display> display = new LinkedHashMap<>();
        JsonObject displayJson = object(json, "display");
        if (displayJson != null) {
            for (String context : CONTEXTS) {
                JsonObject entry = object(displayJson, context);
                if (entry == null) continue;
                display.put(context, new Display(vec(entry, "offset", 0f), vec(entry, "rotation", 0f), vec(entry, "scale", 1f)));
            }
        }
        Weapon weapon = null;
        JsonObject weaponJson = object(json, "weapon");
        if (weaponJson != null) weapon = new Weapon(number(weaponJson, "damage", 4f), number(weaponJson, "speed", 1.6f));
        Tool tool = null;
        JsonObject toolJson = object(json, "tool");
        if (toolJson != null) {
            List<String> types = new ArrayList<>();
            JsonElement typesJson = toolJson.get("types");
            if (typesJson != null && typesJson.isJsonArray()) {
                for (JsonElement type : typesJson.getAsJsonArray()) {
                    String value = type.getAsString().toLowerCase(Locale.ROOT);
                    if (TOOL_TYPES.contains(value)) types.add(value);
                }
            }
            String tier = string(toolJson, "tier", "iron").toLowerCase(Locale.ROOT);
            tool = new Tool(types, TIERS.contains(tier) ? tier : "iron", number(toolJson, "speed", 6f));
        }
        Food food = null;
        JsonObject foodJson = object(json, "food");
        if (foodJson != null) {
            List<FoodEffect> effects = new ArrayList<>();
            JsonElement effectsJson = foodJson.get("effects");
            if (effectsJson != null && effectsJson.isJsonArray()) {
                for (JsonElement element : effectsJson.getAsJsonArray()) {
                    if (!element.isJsonObject()) continue;
                    JsonObject effect = element.getAsJsonObject();
                    effects.add(new FoodEffect(string(effect, "id", "minecraft:regeneration"), (int) number(effect, "seconds", 5f),
                            (int) number(effect, "amplifier", 0f), number(effect, "chance", 1f)));
                }
            }
            food = new Food((int) number(foodJson, "nutrition", 4f), number(foodJson, "saturation", 0.3f), bool(foodJson, "always", false),
                    bool(foodJson, "fast", false), bool(foodJson, "drink", false), effects);
        }
        Armor armor = null;
        JsonObject armorJson = object(json, "armor");
        if (kind.startsWith("armor_")) {
            if (armorJson == null) armorJson = new JsonObject();
            armor = new Armor((int) number(armorJson, "defense", 2f), number(armorJson, "toughness", 0f),
                    number(armorJson, "knockback_resistance", 0f), string(armorJson, "texture", id.getNamespace() + ":" + id.getPath()));
        }
        return new ItemDefinition(id, kind, string(json, "name", titleCase(id.getPath())), List.copyOf(description),
                rarity(string(json, "rarity", "common")), (int) number(json, "stack", 64f), bool(json, "foil", false),
                bool(json, "fire_resistant", false), string(json, "icon", ""), string(json, "model", ""), bool(json, "handheld", weapon != null || tool != null),
                Map.copyOf(display), weapon, (int) number(json, "durability", 0f), (int) number(json, "enchantability", 0f), tool, food, armor);
    }

    public static ItemDefinition parse(ResourceLocation id, String text) {
        return parse(id, JsonParser.parseString(text).getAsJsonObject());
    }

    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("kind", kind);
        json.addProperty("name", name);
        if (!description.isEmpty()) {
            JsonArray lines = new JsonArray();
            description.forEach(lines::add);
            json.add("description", lines);
        }
        json.addProperty("rarity", rarity);
        json.addProperty("stack", stack);
        if (foil) json.addProperty("foil", true);
        if (fireResistant) json.addProperty("fire_resistant", true);
        if (icon != null && !icon.isEmpty()) json.addProperty("icon", icon);
        if (model != null && !model.isEmpty()) json.addProperty("model", model);
        json.addProperty("handheld", handheld);
        if (!display.isEmpty()) {
            JsonObject displayJson = new JsonObject();
            for (String context : CONTEXTS) {
                Display value = display.get(context);
                if (value == null) continue;
                JsonObject entry = new JsonObject();
                entry.add("offset", array(value.offset()));
                entry.add("rotation", array(value.rotation()));
                entry.add("scale", array(value.scale()));
                displayJson.add(context, entry);
            }
            json.add("display", displayJson);
        }
        if (weapon != null) {
            JsonObject weaponJson = new JsonObject();
            weaponJson.addProperty("damage", weapon.damage());
            weaponJson.addProperty("speed", weapon.speed());
            json.add("weapon", weaponJson);
        }
        if (durability > 0) json.addProperty("durability", durability);
        if (enchantability > 0) json.addProperty("enchantability", enchantability);
        if (tool != null) {
            JsonObject toolJson = new JsonObject();
            JsonArray types = new JsonArray();
            tool.types().forEach(types::add);
            toolJson.add("types", types);
            toolJson.addProperty("tier", tool.tier());
            toolJson.addProperty("speed", tool.speed());
            json.add("tool", toolJson);
        }
        if (food != null) {
            JsonObject foodJson = new JsonObject();
            foodJson.addProperty("nutrition", food.nutrition());
            foodJson.addProperty("saturation", food.saturation());
            if (food.always()) foodJson.addProperty("always", true);
            if (food.fast()) foodJson.addProperty("fast", true);
            if (food.drink()) foodJson.addProperty("drink", true);
            if (!food.effects().isEmpty()) {
                JsonArray effects = new JsonArray();
                for (FoodEffect effect : food.effects()) {
                    JsonObject entry = new JsonObject();
                    entry.addProperty("id", effect.effect());
                    entry.addProperty("seconds", effect.seconds());
                    entry.addProperty("amplifier", effect.amplifier());
                    entry.addProperty("chance", effect.chance());
                    effects.add(entry);
                }
                foodJson.add("effects", effects);
            }
            json.add("food", foodJson);
        }
        if (armor != null) {
            JsonObject armorJson = new JsonObject();
            armorJson.addProperty("defense", armor.defense());
            armorJson.addProperty("toughness", armor.toughness());
            if (armor.knockbackResistance() > 0f) armorJson.addProperty("knockback_resistance", armor.knockbackResistance());
            armorJson.addProperty("texture", armor.texture());
            json.add("armor", armorJson);
        }
        return json;
    }

    public String toPrettyJson() {
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(toJson());
    }

    private static String rarity(String raw) {
        String value = raw.toLowerCase(Locale.ROOT);
        return RARITIES.contains(value) ? value : "common";
    }

    private static JsonArray array(float[] values) {
        JsonArray out = new JsonArray();
        for (float value : values) out.add(value);
        return out;
    }

    private static float[] vec(JsonObject json, String key, float fallback) {
        float[] out = {fallback, fallback, fallback};
        JsonElement element = json.get(key);
        if (element == null) return out;
        if (element.isJsonArray()) {
            JsonArray values = element.getAsJsonArray();
            for (int i = 0; i < 3 && i < values.size(); i++) out[i] = values.get(i).getAsFloat();
        } else if (element.isJsonPrimitive()) {
            float value = element.getAsFloat();
            out[0] = value;
            out[1] = value;
            out[2] = value;
        }
        return out;
    }

    private static JsonObject object(JsonObject json, String key) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    private static String string(JsonObject json, String key, String fallback) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonPrimitive() ? element.getAsString() : fallback;
    }

    private static float number(JsonObject json, String key, float fallback) {
        JsonElement element = json.get(key);
        if (element == null || !element.isJsonPrimitive()) return fallback;
        try {
            return element.getAsFloat();
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static boolean bool(JsonObject json, String key, boolean fallback) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonPrimitive() ? element.getAsBoolean() : fallback;
    }

    public static String titleCase(String path) {
        String last = path.substring(path.lastIndexOf('/') + 1);
        StringBuilder out = new StringBuilder();
        for (String part : last.split("_")) {
            if (part.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return out.length() == 0 ? last : out.toString();
    }
}

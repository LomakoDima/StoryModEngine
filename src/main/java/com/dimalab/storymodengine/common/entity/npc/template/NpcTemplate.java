package com.dimalab.storymodengine.common.entity.npc.template;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public record NpcTemplate(
        ResourceLocation id,
        Appearance appearance,
        Stats stats,
        Behavior behavior,
        Equipment equipment,
        Inventory inventory,
        Interaction interaction) {

    public static final List<String> SLOTS = List.of("head", "chest", "legs", "feet", "mainhand", "offhand");
    public static final List<String> MODES = List.of("passive", "hostile", "stationary");
    public static final List<String> HITBOXES = List.of("pushable", "solid", "ghost");
    public static final List<String> ANIMATION_MODES = List.of("loop", "once", "freeze");
    public static final List<String> ACTION_TYPES = List.of("none", "dialogue", "shop", "trade", "inventory", "flow", "script");
    public static final int MAX_INVENTORY = 54;

    public record Appearance(String displayName, boolean nameVisible, String model, String skin, float scale, float bodyWidth,
                             String hitbox, String animation, String animationMode, boolean glowing) {
    }

    public record Stats(float health, Map<String, Double> attributes, boolean invulnerable, boolean silent, boolean noGravity) {
    }

    public record LookAt(boolean enabled, float range) {
    }

    public record Wander(boolean enabled, float speed, float radius) {
    }

    public record PatrolPoint(double x, double y, double z, int waitTicks) {
    }

    public record Patrol(boolean enabled, List<PatrolPoint> points, boolean loop, float speed) {
    }

    public record AttackMonsters(boolean enabled, float range) {
    }

    public record PickupLoot(boolean enabled, float radius, String item) {
    }

    public record StayHome(boolean enabled, float radius) {
    }

    public record Behavior(String mode, LookAt lookAtPlayer, Wander wander, Patrol patrol, AttackMonsters attackMonsters,
                           PickupLoot pickupLoot, StayHome stayHome) {

        public int enabledCount() {
            int count = 0;
            if (lookAtPlayer.enabled()) count++;
            if (wander.enabled()) count++;
            if (patrol.enabled()) count++;
            if (attackMonsters.enabled()) count++;
            if (pickupLoot.enabled()) count++;
            if (stayHome.enabled()) count++;
            return count;
        }
    }

    public record Stack(String id, String nbt, int count) {

        public static final Stack EMPTY = new Stack("", "", 1);

        public Stack {
            id = id == null ? "" : id;
            nbt = nbt == null ? "" : nbt;
            count = Math.max(1, Math.min(count, 64));
        }

        public boolean isEmpty() {
            return id.isBlank();
        }

        public ItemStack toStack() {
            if (isEmpty()) return ItemStack.EMPTY;
            ResourceLocation location = ResourceLocation.tryParse(id.contains(":") ? id : "minecraft:" + id);
            if (location == null) return ItemStack.EMPTY;
            Item item = ForgeRegistries.ITEMS.getValue(location);
            if (item == null || item == Items.AIR) return ItemStack.EMPTY;
            ItemStack stack = new ItemStack(item, Math.min(count, item.getMaxStackSize()));
            if (!nbt.isBlank()) {
                try {
                    stack.setTag(TagParser.parseTag(nbt));
                } catch (Exception ignored) {
                }
            }
            return stack;
        }

        public static Stack of(ItemStack stack) {
            if (stack.isEmpty()) return EMPTY;
            ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
            return new Stack(key == null ? "" : key.toString(), stack.hasTag() ? stack.getTag().toString() : "", stack.getCount());
        }

        static Stack parse(JsonElement element) {
            if (element == null || element.isJsonNull()) return EMPTY;
            if (element.isJsonPrimitive()) return new Stack(element.getAsString(), "", 1);
            if (!element.isJsonObject()) return EMPTY;
            JsonObject object = element.getAsJsonObject();
            return new Stack(GsonHelper.getAsString(object, "id", ""), GsonHelper.getAsString(object, "nbt", ""), GsonHelper.getAsInt(object, "count", 1));
        }

        JsonElement toJson() {
            if (nbt.isBlank() && count == 1) return new JsonPrimitive(id);
            JsonObject object = new JsonObject();
            object.addProperty("id", id);
            if (!nbt.isBlank()) object.addProperty("nbt", nbt);
            if (count != 1) object.addProperty("count", count);
            return object;
        }
    }

    public record Equipment(Map<String, Stack> slots, String combatWeapon) {

        public Stack slot(String name) {
            Stack stack = slots.get(name);
            return stack == null ? Stack.EMPTY : stack;
        }
    }

    public record Inventory(int size, List<Stack> items) {
    }

    public record Action(String type, String target) {

        public static final Action NONE = new Action("none", "");

        public boolean isNone() {
            return "none".equals(type);
        }
    }

    public record Interaction(Action onInteract, Action onShiftInteract) {
    }

    public static NpcTemplate defaults(ResourceLocation id) {
        return parse(id, new JsonObject());
    }

    public static NpcTemplate parse(ResourceLocation id, String text) {
        return parse(id, JsonParser.parseString(text).getAsJsonObject());
    }

    public static NpcTemplate parse(ResourceLocation id, JsonObject root) {
        JsonObject a = object(root, "appearance");
        Appearance appearance = new Appearance(
                GsonHelper.getAsString(a, "displayName", id.getPath()),
                GsonHelper.getAsBoolean(a, "nameVisible", true),
                GsonHelper.getAsString(a, "model", "player_model"),
                GsonHelper.getAsString(a, "skin", ""),
                clamp(GsonHelper.getAsFloat(a, "scale", 1f), 0.1f, 8f),
                GsonHelper.getAsFloat(a, "bodyWidth", -1f),
                choice(GsonHelper.getAsString(a, "hitbox", "pushable"), HITBOXES),
                GsonHelper.getAsString(a, "animation", ""),
                choice(GsonHelper.getAsString(a, "animationMode", "loop"), ANIMATION_MODES),
                GsonHelper.getAsBoolean(a, "glowing", false));

        JsonObject s = object(root, "stats");
        Map<String, Double> attributes = new LinkedHashMap<>();
        JsonObject attributeJson = object(s, "attributes");
        for (Map.Entry<String, JsonElement> entry : attributeJson.entrySet()) {
            if (entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isNumber()) {
                attributes.put(entry.getKey(), entry.getValue().getAsDouble());
            }
        }
        Stats stats = new Stats(
                clamp(GsonHelper.getAsFloat(s, "health", 20f), 1f, 100000f),
                attributes,
                GsonHelper.getAsBoolean(s, "invulnerable", false),
                GsonHelper.getAsBoolean(s, "silent", false),
                GsonHelper.getAsBoolean(s, "noGravity", false));

        JsonObject b = object(root, "behavior");
        JsonObject look = object(b, "lookAtPlayer");
        JsonObject wander = object(b, "wander");
        JsonObject patrol = object(b, "patrol");
        JsonObject attack = object(b, "attackMonsters");
        JsonObject loot = object(b, "pickupLoot");
        JsonObject home = object(b, "stayHome");
        List<PatrolPoint> points = new ArrayList<>();
        JsonArray pointJson = GsonHelper.getAsJsonArray(patrol, "points", new JsonArray());
        for (JsonElement element : pointJson) {
            if (!element.isJsonObject()) continue;
            JsonObject p = element.getAsJsonObject();
            points.add(new PatrolPoint(GsonHelper.getAsDouble(p, "x", 0), GsonHelper.getAsDouble(p, "y", 0),
                    GsonHelper.getAsDouble(p, "z", 0), Math.max(0, GsonHelper.getAsInt(p, "wait", 0))));
        }
        Behavior behavior = new Behavior(
                choice(GsonHelper.getAsString(b, "mode", "passive"), MODES),
                new LookAt(GsonHelper.getAsBoolean(look, "enabled", true), clamp(GsonHelper.getAsFloat(look, "range", 8f), 1f, 64f)),
                new Wander(GsonHelper.getAsBoolean(wander, "enabled", true), clamp(GsonHelper.getAsFloat(wander, "speed", 1f), 0.1f, 4f),
                        clamp(GsonHelper.getAsFloat(wander, "radius", 0f), 0f, 128f)),
                new Patrol(GsonHelper.getAsBoolean(patrol, "enabled", false), List.copyOf(points),
                        GsonHelper.getAsBoolean(patrol, "loop", true), clamp(GsonHelper.getAsFloat(patrol, "speed", 1f), 0.1f, 4f)),
                new AttackMonsters(GsonHelper.getAsBoolean(attack, "enabled", false), clamp(GsonHelper.getAsFloat(attack, "range", 16f), 1f, 64f)),
                new PickupLoot(GsonHelper.getAsBoolean(loot, "enabled", false), clamp(GsonHelper.getAsFloat(loot, "radius", 8f), 1f, 64f),
                        GsonHelper.getAsString(loot, "item", "")),
                new StayHome(GsonHelper.getAsBoolean(home, "enabled", false), clamp(GsonHelper.getAsFloat(home, "radius", 16f), 1f, 256f)));

        JsonObject e = object(root, "equipment");
        Map<String, Stack> slots = new LinkedHashMap<>();
        for (String slot : SLOTS) {
            Stack stack = Stack.parse(e.get(slot));
            if (!stack.isEmpty()) slots.put(slot, stack);
        }
        Equipment equipment = new Equipment(slots, GsonHelper.getAsString(e, "combatWeapon", ""));

        JsonObject i = object(root, "inventory");
        List<Stack> items = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(i, "items", new JsonArray())) {
            items.add(Stack.parse(element));
        }
        int size = Math.max(0, Math.min(GsonHelper.getAsInt(i, "size", 0), MAX_INVENTORY));
        while (items.size() > size) items.remove(items.size() - 1);
        Inventory inventory = new Inventory(size, List.copyOf(items));

        JsonObject n = object(root, "interaction");
        Interaction interaction = new Interaction(action(object(n, "onInteract")), action(object(n, "onShiftInteract")));

        return new NpcTemplate(id, appearance, stats, behavior, equipment, inventory, interaction);
    }

    private static Action action(JsonObject json) {
        String type = choice(GsonHelper.getAsString(json, "type", "none"), ACTION_TYPES);
        return new Action(type, GsonHelper.getAsString(json, "target", ""));
    }

    public JsonObject toJson() {
        JsonObject root = new JsonObject();

        JsonObject a = new JsonObject();
        a.addProperty("displayName", appearance.displayName());
        a.addProperty("nameVisible", appearance.nameVisible());
        a.addProperty("model", appearance.model());
        a.addProperty("skin", appearance.skin());
        a.addProperty("scale", appearance.scale());
        a.addProperty("bodyWidth", appearance.bodyWidth());
        a.addProperty("hitbox", appearance.hitbox());
        a.addProperty("animation", appearance.animation());
        a.addProperty("animationMode", appearance.animationMode());
        a.addProperty("glowing", appearance.glowing());
        root.add("appearance", a);

        JsonObject s = new JsonObject();
        s.addProperty("health", stats.health());
        JsonObject attributes = new JsonObject();
        stats.attributes().forEach(attributes::addProperty);
        s.add("attributes", attributes);
        s.addProperty("invulnerable", stats.invulnerable());
        s.addProperty("silent", stats.silent());
        s.addProperty("noGravity", stats.noGravity());
        root.add("stats", s);

        JsonObject b = new JsonObject();
        b.addProperty("mode", behavior.mode());
        JsonObject look = new JsonObject();
        look.addProperty("enabled", behavior.lookAtPlayer().enabled());
        look.addProperty("range", behavior.lookAtPlayer().range());
        b.add("lookAtPlayer", look);
        JsonObject wander = new JsonObject();
        wander.addProperty("enabled", behavior.wander().enabled());
        wander.addProperty("speed", behavior.wander().speed());
        wander.addProperty("radius", behavior.wander().radius());
        b.add("wander", wander);
        JsonObject patrol = new JsonObject();
        patrol.addProperty("enabled", behavior.patrol().enabled());
        JsonArray points = new JsonArray();
        for (PatrolPoint point : behavior.patrol().points()) {
            JsonObject p = new JsonObject();
            p.addProperty("x", point.x());
            p.addProperty("y", point.y());
            p.addProperty("z", point.z());
            if (point.waitTicks() > 0) p.addProperty("wait", point.waitTicks());
            points.add(p);
        }
        patrol.add("points", points);
        patrol.addProperty("loop", behavior.patrol().loop());
        patrol.addProperty("speed", behavior.patrol().speed());
        b.add("patrol", patrol);
        JsonObject attack = new JsonObject();
        attack.addProperty("enabled", behavior.attackMonsters().enabled());
        attack.addProperty("range", behavior.attackMonsters().range());
        b.add("attackMonsters", attack);
        JsonObject loot = new JsonObject();
        loot.addProperty("enabled", behavior.pickupLoot().enabled());
        loot.addProperty("radius", behavior.pickupLoot().radius());
        loot.addProperty("item", behavior.pickupLoot().item());
        b.add("pickupLoot", loot);
        JsonObject home = new JsonObject();
        home.addProperty("enabled", behavior.stayHome().enabled());
        home.addProperty("radius", behavior.stayHome().radius());
        b.add("stayHome", home);
        root.add("behavior", b);

        JsonObject e = new JsonObject();
        for (String slot : SLOTS) {
            Stack stack = equipment.slot(slot);
            if (!stack.isEmpty()) e.add(slot, stack.toJson());
        }
        e.addProperty("combatWeapon", equipment.combatWeapon());
        root.add("equipment", e);

        JsonObject i = new JsonObject();
        i.addProperty("size", inventory.size());
        JsonArray items = new JsonArray();
        for (Stack stack : inventory.items()) items.add(stack.isEmpty() ? new JsonPrimitive("") : stack.toJson());
        i.add("items", items);
        root.add("inventory", i);

        JsonObject n = new JsonObject();
        n.add("onInteract", actionJson(interaction.onInteract()));
        n.add("onShiftInteract", actionJson(interaction.onShiftInteract()));
        root.add("interaction", n);
        return root;
    }

    private static JsonObject actionJson(Action action) {
        JsonObject json = new JsonObject();
        json.addProperty("type", action.type());
        json.addProperty("target", action.target());
        return json;
    }

    public String toPrettyJson() {
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(toJson());
    }

    public NpcTemplate withOverrides(JsonObject overrides) {
        if (overrides == null || overrides.size() == 0) return this;
        return parse(id, merge(toJson(), overrides));
    }

    public static JsonObject merge(JsonObject base, JsonObject overrides) {
        JsonObject result = base.deepCopy();
        for (Map.Entry<String, JsonElement> entry : overrides.entrySet()) {
            JsonElement existing = result.get(entry.getKey());
            JsonElement value = entry.getValue();
            if (existing != null && existing.isJsonObject() && value.isJsonObject()) {
                result.add(entry.getKey(), merge(existing.getAsJsonObject(), value.getAsJsonObject()));
            } else {
                result.add(entry.getKey(), value.deepCopy());
            }
        }
        return result;
    }

    public static JsonElement at(JsonObject root, String path) {
        JsonElement current = root;
        for (String part : path.split("\\.")) {
            if (current == null || !current.isJsonObject()) return null;
            current = current.getAsJsonObject().get(part);
        }
        return current;
    }

    public static JsonObject with(JsonObject root, String path, JsonElement value) {
        JsonObject result = root.deepCopy();
        String[] parts = path.split("\\.");
        JsonObject current = result;
        for (int i = 0; i < parts.length - 1; i++) {
            JsonElement next = current.get(parts[i]);
            if (next == null || !next.isJsonObject()) {
                next = new JsonObject();
                current.add(parts[i], next);
            }
            current = next.getAsJsonObject();
        }
        current.add(parts[parts.length - 1], value.deepCopy());
        return result;
    }

    public static JsonObject without(JsonObject root, String path) {
        JsonObject result = root.deepCopy();
        removePath(result, path.split("\\."), 0);
        return result;
    }

    private static boolean removePath(JsonObject object, String[] parts, int index) {
        if (index == parts.length - 1) {
            object.remove(parts[index]);
        } else {
            JsonElement next = object.get(parts[index]);
            if (next != null && next.isJsonObject() && removePath(next.getAsJsonObject(), parts, index + 1)) {
                object.remove(parts[index]);
            }
        }
        return object.size() == 0;
    }

    public static boolean overridden(JsonObject overrides, String path) {
        if (overrides == null) return false;
        JsonElement value = at(overrides, path);
        if (value != null) return true;
        String prefix = path;
        int dot;
        while ((dot = prefix.lastIndexOf('.')) > 0) {
            prefix = prefix.substring(0, dot);
            JsonElement parent = at(overrides, prefix);
            if (parent != null && !parent.isJsonObject()) return true;
        }
        return false;
    }

    private static JsonObject object(JsonObject parent, String key) {
        JsonElement element = parent.get(key);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : new JsonObject();
    }

    private static float clamp(float value, float min, float max) {
        if (!Float.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }

    private static String choice(String value, List<String> allowed) {
        String lower = value == null ? "" : value.toLowerCase(Locale.ROOT);
        return allowed.contains(lower) ? lower : allowed.get(0);
    }
}

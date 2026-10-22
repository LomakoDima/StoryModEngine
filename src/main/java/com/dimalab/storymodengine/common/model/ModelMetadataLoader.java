package com.dimalab.storymodengine.common.model;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.model.rig.HumanoidRoles;
import com.dimalab.storymodengine.common.model.rig.RigBone;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ModelMetadataLoader {

    private static final Gson GSON = new Gson();

    private ModelMetadataLoader() {
    }

    public static ModelMetadata parse(ResourceLocation source, byte[] bytes) {
        try {
            JsonObject root = GSON.fromJson(new String(bytes, StandardCharsets.UTF_8), JsonObject.class);
            if (root == null) {
                return ModelMetadata.EMPTY;
            }
            return new ModelMetadata(parseRig(source, root), parseFacing(source, root), parseAliases(source, root),
                    parseSkinMaterialIndex(source, root), parseAnimationController(root), parseDisableCulling(root),
                    parseHitboxExcludeNodes(source, root), parseForceRenderPath(source, root), parseEvents(source, root),
                    parseAnimationLibraries(source, root), parseHumanoid(source, root));
        } catch (Exception e) {
            EngineLog.channel("Model").error("Failed to parse metadata for " + source + " — the model will load without it", e);
            return ModelMetadata.EMPTY;
        }
    }

    private static ModelMetadata.Facing parseFacing(ResourceLocation source, JsonObject root) {
        if (!root.has("facing") || root.get("facing").isJsonNull()) {
            return ModelMetadata.Facing.AUTO;
        }
        String raw = GsonHelper.getAsString(root, "facing").toUpperCase(Locale.ROOT);
        try {
            return ModelMetadata.Facing.valueOf(raw);
        } catch (IllegalArgumentException e) {
            EngineLog.channel("Model").warn("{}: unknown facing '{}' — expected auto/gltf/minecraft; using auto", source, raw);
            return ModelMetadata.Facing.AUTO;
        }
    }

    private static List<RigBone> parseRig(ResourceLocation source, JsonObject root) {
        if (!root.has("rig") || root.get("rig").isJsonNull()) {
            return List.of();
        }
        JsonArray bones = GsonHelper.getAsJsonArray(root, "rig");
        List<RigBone> parsed = new ArrayList<>(bones.size());
        for (JsonElement element : bones) {
            JsonObject bone = element.getAsJsonObject();
            String name = GsonHelper.getAsString(bone, "name");
            String parent = bone.has("parent") && !bone.get("parent").isJsonNull()
                    ? GsonHelper.getAsString(bone, "parent") : null;
            String anchor = GsonHelper.getAsString(bone, "anchor");

            List<String> members = new ArrayList<>();
            if (bone.has("members") && !bone.get("members").isJsonNull()) {
                for (JsonElement member : GsonHelper.getAsJsonArray(bone, "members")) {
                    members.add(member.getAsString());
                }
            }
            parsed.add(new RigBone(name, parent, anchor, List.copyOf(members)));
        }
        EngineLog.channel("Model").debug("{}: rig with {} bone(s)", source, parsed.size());
        return List.copyOf(parsed);
    }

    private static Integer parseSkinMaterialIndex(ResourceLocation source, JsonObject root) {
        if (!root.has("skinMaterial") || root.get("skinMaterial").isJsonNull()) {
            return null;
        }
        try {
            return GsonHelper.getAsInt(root, "skinMaterial");
        } catch (Exception e) {
            EngineLog.channel("Model").warn("{}: 'skinMaterial' must be a material index (integer) — ignoring", source);
            return null;
        }
    }

    private static String parseAnimationController(JsonObject root) {
        if (!root.has("animationController") || root.get("animationController").isJsonNull()) {
            return null;
        }
        return GsonHelper.getAsString(root, "animationController");
    }

    private static List<ResourceLocation> parseAnimationLibraries(ResourceLocation source, JsonObject root) {
        if (!root.has("animationLibraries") || !root.get("animationLibraries").isJsonArray()) {
            return List.of();
        }
        List<ResourceLocation> parsed = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(root, "animationLibraries")) {
            ResourceLocation id = ResourceLocation.tryParse(element.getAsString());
            if (id == null) {
                EngineLog.channel("Model").warn("{}: invalid animation library id '{}' — skipped", source, element.getAsString());
                continue;
            }
            parsed.add(id);
        }
        return List.copyOf(parsed);
    }

    private static HumanoidRoles parseHumanoid(ResourceLocation source, JsonObject root) {
        if (!root.has("humanoid") || !root.get("humanoid").isJsonObject()) {
            return null;
        }
        try {
            return HumanoidRoles.parse(root.getAsJsonObject("humanoid"));
        } catch (Exception e) {
            EngineLog.channel("Model").warn("{}: invalid 'humanoid' block — ignoring ({})", source, e.getMessage());
            return null;
        }
    }

    private static boolean parseDisableCulling(JsonObject root) {
        if (!root.has("disableCulling") || root.get("disableCulling").isJsonNull()) {
            return false;
        }
        try {
            return GsonHelper.getAsBoolean(root, "disableCulling");
        } catch (Exception e) {
            EngineLog.channel("Model").warn("'disableCulling' must be true/false — ignoring");
            return false;
        }
    }

    private static List<String> parseHitboxExcludeNodes(ResourceLocation source, JsonObject root) {
        if (!root.has("hitboxExcludeNodes") || root.get("hitboxExcludeNodes").isJsonNull()) {
            return List.of();
        }
        List<String> parsed = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(root, "hitboxExcludeNodes")) {
            parsed.add(element.getAsString());
        }
        EngineLog.channel("Model").debug("{}: {} hitbox-excluded node(s)", source, parsed.size());
        return List.copyOf(parsed);
    }

    private static RenderPath parseForceRenderPath(ResourceLocation source, JsonObject root) {
        if (!root.has("forceRenderPath") || root.get("forceRenderPath").isJsonNull()) {
            return null;
        }
        String raw = GsonHelper.getAsString(root, "forceRenderPath").toUpperCase(Locale.ROOT);
        try {
            return RenderPath.valueOf(raw);
        } catch (IllegalArgumentException e) {
            EngineLog.channel("Model").warn("{}: unknown forceRenderPath '{}' — expected pipeline/batching; using the automatic heuristic", source, raw);
            return null;
        }
    }

    private static Map<String, List<AnimationEventDef>> parseEvents(ResourceLocation source, JsonObject root) {
        if (!root.has("events") || !root.get("events").isJsonObject()) {
            return Map.of();
        }
        JsonObject events = root.getAsJsonObject("events");
        Map<String, List<AnimationEventDef>> parsed = new LinkedHashMap<>();
        for (String clip : events.keySet()) {
            JsonElement value = events.get(clip);
            if (!value.isJsonArray()) {
                EngineLog.channel("Model").warn("{}: events.{} must be an array of events — ignoring", source, clip);
                continue;
            }
            List<AnimationEventDef> list = new ArrayList<>();
            int index = 0;
            for (JsonElement element : value.getAsJsonArray()) {
                try {
                    list.add(parseEvent(element.getAsJsonObject()));
                } catch (Exception e) {
                    EngineLog.channel("Model").warn("{}: events.{}[{}] is invalid ({}) — skipped", source, clip, index, e.getMessage());
                }
                index++;
            }
            if (!list.isEmpty()) {
                list.sort((a, b) -> Float.compare(a.time(), b.time()));
                parsed.put(clip, List.copyOf(list));
            }
        }
        EngineLog.channel("Model").debug("{}: animation events for {} clip(s)", source, parsed.size());
        return Map.copyOf(parsed);
    }

    private static AnimationEventDef parseEvent(JsonObject event) {
        float time = GsonHelper.getAsFloat(event, "time");
        String vfx = GsonHelper.getAsString(event, "vfx", null);
        String sound = GsonHelper.getAsString(event, "sound", null);
        if (vfx == null && sound == null) {
            throw new IllegalArgumentException("an event needs \"vfx\" or \"sound\"");
        }
        float ox = 0f;
        float oy = 0f;
        float oz = 0f;
        if (event.has("offset")) {
            JsonArray offset = GsonHelper.getAsJsonArray(event, "offset");
            ox = offset.get(0).getAsFloat();
            oy = offset.get(1).getAsFloat();
            oz = offset.get(2).getAsFloat();
        }
        Map<String, Double> params = new LinkedHashMap<>();
        if (event.has("params")) {
            JsonObject object = GsonHelper.getAsJsonObject(event, "params");
            for (String key : object.keySet()) {
                JsonElement param = object.get(key);
                if (param.isJsonPrimitive() && param.getAsJsonPrimitive().isString()) {
                    String raw = param.getAsString().replace("#", "");
                    long argb = Long.parseLong(raw, 16);
                    if (raw.length() == 6) {
                        argb |= 0xFF000000L;
                    }
                    params.put(key, (double) (int) argb);
                } else {
                    params.put(key, param.getAsDouble());
                }
            }
        }
        return new AnimationEventDef(Math.max(0f, time), vfx, GsonHelper.getAsString(event, "bone", null),
                GsonHelper.getAsBoolean(event, "follow", false), GsonHelper.getAsFloat(event, "duration", 0f),
                ox, oy, oz, Map.copyOf(params), sound,
                GsonHelper.getAsFloat(event, "volume", 1f), GsonHelper.getAsFloat(event, "pitch", 1f));
    }

    private static Map<String, String> parseAliases(ResourceLocation source, JsonObject root) {
        if (!root.has("aliases") || root.get("aliases").isJsonNull()) {
            return Map.of();
        }
        JsonObject aliases = GsonHelper.getAsJsonObject(root, "aliases");
        Map<String, String> parsed = new LinkedHashMap<>();
        for (String engineName : aliases.keySet()) {
            parsed.put(engineName, aliases.get(engineName).getAsString());
        }
        EngineLog.channel("Model").debug("{}: {} alias(es)", source, parsed.size());
        return Map.copyOf(parsed);
    }
}

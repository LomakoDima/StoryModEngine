package com.dimalab.storymodengine.common.cinematic.json;

import com.dimalab.storymodengine.common.cinematic.CutsceneDefinition;
import com.dimalab.storymodengine.common.cinematic.Shot;
import com.dimalab.storymodengine.api.cinematic.SkipPolicy;
import com.dimalab.storymodengine.common.cinematic.binding.LookAt;
import com.dimalab.storymodengine.common.cinematic.registry.CutsceneRegistry;
import com.dimalab.storymodengine.common.cinematic.state.Subtitle;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.cinematic.format.SmeCutscene;
import com.dimalab.storymodengine.common.cinematic.format.SmeCutsceneFile;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import com.dimalab.storymodengine.common.cinematic.track.VfxTrack;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;

import com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin;
import com.dimalab.storymodengine.common.cinematic.curve.CurveCameraTrack;
import com.dimalab.storymodengine.common.cinematic.curve.CurveJson;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.dimalab.storymodengine.common.cinematic.CutsceneDefinition.pos;
import static com.dimalab.storymodengine.common.cinematic.CutsceneDefinition.rot;

public final class CutsceneJsonLoader extends SimplePreparableReloadListener<CutsceneJsonLoader.Prepared> {

    private static final float TICKS_PER_SECOND = 20f;
    private static final String FOLDER = SmeCutscene.FOLDER;

    public static final class Prepared {
        final Map<ResourceLocation, JsonObject> sources = new LinkedHashMap<>();
        final Map<ResourceLocation, List<ResourceLocation>> files = new LinkedHashMap<>();
        final Map<ResourceLocation, SmeCutsceneFile> containers = new LinkedHashMap<>();
    }

    public CutsceneJsonLoader() {
    }

    @Override
    protected Prepared prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
        Prepared prepared = new Prepared();
        Map<ResourceLocation, Resource> found = resourceManager.listResources(FOLDER,
                location -> location.getPath().endsWith(".json") || SmeCutscene.isContainerPath(location.getPath()));
        List<ResourceLocation> ordered = new ArrayList<>(found.keySet());
        ordered.sort(Comparator.comparing((ResourceLocation location) -> SmeCutscene.isContainerPath(location.getPath()))
                .thenComparing(ResourceLocation::toString));
        for (ResourceLocation file : ordered) {
            try (InputStream input = found.get(file).open()) {
                byte[] bytes = input.readAllBytes();
                if (SmeCutscene.isContainerPath(file.getPath())) {
                    SmeCutsceneFile container = SmeCutscene.decode(bytes);
                    Map<ResourceLocation, JsonObject> entries = SmeCutscene.entries(file, container.root);
                    prepared.sources.putAll(entries);
                    prepared.files.put(file, new ArrayList<>(entries.keySet()));
                    prepared.containers.put(file, container);
                } else {
                    JsonObject json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                    ResourceLocation id = SmeCutscene.baseId(file);
                    prepared.sources.put(id, json);
                    prepared.files.put(file, List.of(id));
                }
            } catch (Exception e) {
                EngineLog.channel("Cinematic").error("Failed to read cutscene file '" + file + "' — skipping", e);
            }
        }
        return prepared;
    }

    @Override
    protected void apply(Prepared prepared, ResourceManager resourceManager, ProfilerFiller profiler) {
        int loaded = 0;
        Map<ResourceLocation, JsonObject> sources = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, JsonObject> entry : prepared.sources.entrySet()) {
            ResourceLocation id = entry.getKey();
            try {
                JsonObject json = entry.getValue();
                CutsceneDefinition definition = parse(id, json);
                CutsceneRegistry.register(definition);
                sources.put(id, json);
                loaded++;
            } catch (Exception e) {
                EngineLog.channel("Cinematic").error("Failed to parse cutscene '" + id + "' — skipping", e);
            }
        }
        CutsceneSources.replaceAll(sources, prepared.files, prepared.containers);
        com.dimalab.storymodengine.common.cinematic.network.CutsceneSync.broadcastAll();
        EngineLog.channel("Cinematic").info("Loaded {} cutscene(s) from {} file(s), {} of them .{}",
                loaded, prepared.files.size(), prepared.containers.size(), SmeCutscene.EXTENSION);
    }

    private static boolean hasNonNull(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull();
    }

    public static CutsceneDefinition parse(ResourceLocation id, JsonObject root) {
        boolean seconds = GsonHelper.getAsInt(root, "version", 1) >= 2;
        int durationTicks = seconds
                ? Math.max(1, (int) Math.ceil(GsonHelper.getAsFloat(root, "duration") * TICKS_PER_SECOND))
                : GsonHelper.getAsInt(root, "duration");
        CutsceneDefinition.Builder builder = CutsceneDefinition.define(id).duration(durationTicks);
        if (seconds && hasNonNull(root, "origin")) {
            JsonObject origin = GsonHelper.getAsJsonObject(root, "origin");
            builder.origin(new CutsceneOrigin(
                    GsonHelper.getAsFloat(origin, "x", 0f), GsonHelper.getAsFloat(origin, "y", 0f),
                    GsonHelper.getAsFloat(origin, "z", 0f), GsonHelper.getAsFloat(origin, "yaw", 0f)));
        }

        if (hasNonNull(root, "skipPolicy")) {
            builder.skipPolicy(SkipPolicy.valueOf(GsonHelper.getAsString(root, "skipPolicy")));
        }
        if (hasNonNull(root, "defaultSkipMarker")) {
            builder.defaultSkipMarker(GsonHelper.getAsString(root, "defaultSkipMarker"));
        }

        for (JsonElement e : GsonHelper.getAsJsonArray(root, "shots", new JsonArray())) {
            if (seconds) {
                parseCurveShot(builder, e.getAsJsonObject());
            } else {
                parseShot(builder, e.getAsJsonObject());
            }
        }
        for (JsonElement e : GsonHelper.getAsJsonArray(root, "actors", new JsonArray())) {
            if (seconds && com.dimalab.storymodengine.common.cinematic.curve.CastActor.isCast(e.getAsJsonObject())) {
                continue;
            }
            parseActor(builder, e.getAsJsonObject(), seconds);
        }
        if (seconds) {
            builder.cast(com.dimalab.storymodengine.common.cinematic.curve.CastTrack.parse(GsonHelper.getAsJsonArray(root, "actors", new JsonArray())));
        }
        for (JsonElement e : GsonHelper.getAsJsonArray(root, "subtitles", new JsonArray())) {
            parseSubtitle(builder, e.getAsJsonObject(), seconds);
        }
        for (JsonElement e : GsonHelper.getAsJsonArray(root, "sounds", new JsonArray())) {
            parseSound(builder, e.getAsJsonObject(), seconds);
        }
        for (JsonElement e : GsonHelper.getAsJsonArray(root, "vfx", new JsonArray())) {
            parseVfx(builder, e.getAsJsonObject(), seconds);
        }
        for (JsonElement e : GsonHelper.getAsJsonArray(root, "fades", new JsonArray())) {
            parseFade(builder, e.getAsJsonObject(), seconds);
        }
        for (JsonElement e : GsonHelper.getAsJsonArray(root, "triggers", new JsonArray())) {
            JsonObject o = e.getAsJsonObject();
            builder.trigger(ticks(o, "tick", seconds), new ResourceLocation(GsonHelper.getAsString(o, "id")));
        }
        for (JsonElement e : GsonHelper.getAsJsonArray(root, "markers", new JsonArray())) {
            JsonObject o = e.getAsJsonObject();
            builder.marker(GsonHelper.getAsString(o, "name"), ticks(o, "tick", seconds));
        }
        if (seconds && hasNonNull(root, "environment")) {
            JsonObject environment = GsonHelper.getAsJsonObject(root, "environment");
            builder.environment(new com.dimalab.storymodengine.common.cinematic.track.EnvironmentTrack(
                    CurveJson.channel(environment.get("time"), false),
                    CurveJson.channel(environment.get("weather"), true)));
        }
        if (seconds) {
            for (JsonElement e : GsonHelper.getAsJsonArray(root, "videos", new JsonArray())) {
                JsonObject o = e.getAsJsonObject();
                String video = GsonHelper.getAsString(o, "video", "");
                if (video.isBlank()) {
                    continue;
                }
                builder.video(new com.dimalab.storymodengine.common.cinematic.track.VideoTrack.Clip(
                        video, ticks(o, "start", true), Math.max(1, ticks(o, "duration", true)),
                        Math.max(0.0, GsonHelper.getAsDouble(o, "offset", 0.0)),
                        GsonHelper.getAsFloat(o, "volume", 1f), GsonHelper.getAsString(o, "fit", "contain"),
                        GsonHelper.getAsFloat(o, "opacity", 1f), ticks(o, "fadeIn", 0, true), ticks(o, "fadeOut", 0, true)));
            }
            for (JsonElement e : GsonHelper.getAsJsonArray(root, "takes", new JsonArray())) {
                JsonObject o = e.getAsJsonObject();
                String take = GsonHelper.getAsString(o, "take", "");
                if (take.isBlank()) {
                    continue;
                }
                java.util.Set<Integer> excluded = new java.util.HashSet<>();
                for (JsonElement actorId : GsonHelper.getAsJsonArray(o, "excluded", new JsonArray())) {
                    excluded.add(actorId.getAsInt());
                }
                com.dimalab.storymodengine.common.cinematic.track.TakeTrack.Pivot pivot = null;
                if (hasNonNull(o, "pivot")) {
                    JsonObject p = GsonHelper.getAsJsonObject(o, "pivot");
                    pivot = new com.dimalab.storymodengine.common.cinematic.track.TakeTrack.Pivot(
                            GsonHelper.getAsDouble(p, "x", 0.0), GsonHelper.getAsDouble(p, "y", 0.0),
                            GsonHelper.getAsDouble(p, "z", 0.0), GsonHelper.getAsFloat(p, "yaw", 0f));
                }
                builder.take(new com.dimalab.storymodengine.common.cinematic.track.TakeTrack.Clip(
                        take, ticks(o, "start", true), Math.max(1, ticks(o, "duration", true)), Math.max(0, ticks(o, "offset", 0, true)),
                        "origin".equals(GsonHelper.getAsString(o, "placement", "world")) && pivot != null, pivot, excluded,
                        GsonHelper.getAsBoolean(o, "blocks", true), GsonHelper.getAsBoolean(o, "sounds", true),
                        GsonHelper.getAsBoolean(o, "particles", true), GsonHelper.getAsBoolean(o, "environment", false),
                        GsonHelper.getAsBoolean(o, "hideLive", true), GsonHelper.getAsFloat(o, "volume", 1f)));
            }
            for (JsonElement e : GsonHelper.getAsJsonArray(root, "postfx", new JsonArray())) {
                JsonObject o = e.getAsJsonObject();
                builder.postFx(GsonHelper.getAsString(o, "preset"), ticks(o, "start", true),
                        Math.max(1, ticks(o, "duration", true)), GsonHelper.getAsFloat(o, "strength", 1f));
            }
        }

        return builder.build();
    }

    private static void parseVfx(CutsceneDefinition.Builder builder, JsonObject cue, boolean seconds) {
        int tick = ticks(cue, "tick", seconds);
        VfxTrack.Action action = VfxTrack.Action.valueOf(GsonHelper.getAsString(cue, "action", "play").toUpperCase(Locale.ROOT));
        String name = GsonHelper.getAsString(cue, "name", "");
        ResourceLocation effect = hasNonNull(cue, "effect") ? new ResourceLocation(GsonHelper.getAsString(cue, "effect")) : null;
        Vector3f position = null;
        if (hasNonNull(cue, "position")) {
            JsonArray array = GsonHelper.getAsJsonArray(cue, "position");
            position = new Vector3f(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
        }
        Vector3f offset = null;
        if (hasNonNull(cue, "offset")) {
            JsonArray array = GsonHelper.getAsJsonArray(cue, "offset");
            offset = new Vector3f(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
        }
        Map<String, Double> params = new LinkedHashMap<>();
        if (hasNonNull(cue, "params")) {
            JsonObject object = GsonHelper.getAsJsonObject(cue, "params");
            for (String key : object.keySet()) {
                JsonElement value = object.get(key);
                if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                    params.put(key, (double) (0xFF000000 | parseColor(value.getAsString())));
                } else {
                    params.put(key, value.getAsDouble());
                }
            }
        }
        builder.vfx(new VfxTrack.Cue(tick, action, name, effect,
                GsonHelper.getAsString(cue, "actor", ""), GsonHelper.getAsString(cue, "bone", ""),
                position, offset, GsonHelper.getAsBoolean(cue, "follow", true), Map.copyOf(params),
                GsonHelper.getAsString(cue, "param", ""), GsonHelper.getAsDouble(cue, "value", 0.0),
                GsonHelper.getAsBoolean(cue, "immediate", false)));
    }

    private static void parseShot(CutsceneDefinition.Builder builder, JsonObject shot) {
        int start = GsonHelper.getAsInt(shot, "start");
        int duration = GsonHelper.getAsInt(shot, "duration");
        Shot.Transition transition = hasNonNull(shot, "transition")
                ? Shot.Transition.valueOf(GsonHelper.getAsString(shot, "transition")) : Shot.Transition.CUT;
        int transitionTicks = GsonHelper.getAsInt(shot, "transitionTicks", 0);

        builder.shot(start, duration, transition, transitionTicks, camera -> {
            for (JsonElement e : GsonHelper.getAsJsonArray(shot, "position", new JsonArray())) {
                JsonObject o = e.getAsJsonObject();
                camera.position(GsonHelper.getAsInt(o, "tick"),
                        pos(GsonHelper.getAsFloat(o, "x"), GsonHelper.getAsFloat(o, "y"), GsonHelper.getAsFloat(o, "z")));
            }
            for (JsonElement e : GsonHelper.getAsJsonArray(shot, "rotation", new JsonArray())) {
                JsonObject o = e.getAsJsonObject();
                camera.rotation(GsonHelper.getAsInt(o, "tick"),
                        rot(GsonHelper.getAsFloat(o, "yaw"), GsonHelper.getAsFloat(o, "pitch")));
            }
            for (JsonElement e : GsonHelper.getAsJsonArray(shot, "fov", new JsonArray())) {
                JsonObject o = e.getAsJsonObject();
                camera.fov(GsonHelper.getAsInt(o, "tick"), GsonHelper.getAsFloat(o, "value"));
            }
            for (JsonElement e : GsonHelper.getAsJsonArray(shot, "roll", new JsonArray())) {
                JsonObject o = e.getAsJsonObject();
                camera.roll(GsonHelper.getAsInt(o, "tick"), GsonHelper.getAsFloat(o, "value"));
            }
            if (hasNonNull(shot, "lookAt")) {
                camera.lookAt(parseLookAt(shot.getAsJsonObject("lookAt")));
            }
        });
    }

    private static void parseCurveShot(CutsceneDefinition.Builder builder, JsonObject shot) {
        int start = ticks(shot, "start", true);
        int duration = ticks(shot, "duration", true);
        Shot.Transition transition = hasNonNull(shot, "transition")
                ? Shot.Transition.valueOf(GsonHelper.getAsString(shot, "transition").toUpperCase(Locale.ROOT)) : Shot.Transition.CUT;
        int transitionTicks = ticks(shot, "transitionDuration", 0, true);
        JsonObject camera = hasNonNull(shot, "camera") ? GsonHelper.getAsJsonObject(shot, "camera") : new JsonObject();
        JsonObject translation = hasNonNull(camera, "translation") ? GsonHelper.getAsJsonObject(camera, "translation") : null;
        JsonObject rotation = hasNonNull(camera, "rotation") ? GsonHelper.getAsJsonObject(camera, "rotation") : null;
        LookAt lookAt = hasNonNull(camera, "lookAt") ? parseLookAt(GsonHelper.getAsJsonObject(camera, "lookAt")) : null;
        builder.shot(start, duration, transition, transitionTicks, new CurveCameraTrack(
                CurveJson.channel(translation, "x"), CurveJson.channel(translation, "y"), CurveJson.channel(translation, "z"),
                CurveJson.channel(rotation, "pitch"), CurveJson.channel(rotation, "yaw"), CurveJson.channel(rotation, "roll"),
                CurveJson.channel(camera.get("fov"), false),
                lookAt,
                com.dimalab.storymodengine.common.cinematic.curve.CurveFocus.parse(camera.get("focus"))));
    }

    private static int ticks(JsonObject o, String key, boolean seconds) {
        return seconds ? Math.round(GsonHelper.getAsFloat(o, key) * TICKS_PER_SECOND) : GsonHelper.getAsInt(o, key);
    }

    private static int ticks(JsonObject o, String key, int fallbackTicks, boolean seconds) {
        return hasNonNull(o, key) ? ticks(o, key, seconds) : fallbackTicks;
    }

    private static LookAt parseLookAt(JsonObject o) {
        String type = GsonHelper.getAsString(o, "type");
        return switch (type) {
            case "entity" -> LookAt.entity(GsonHelper.getAsString(o, "binding"));
            case "position" -> LookAt.position(new Vector3f(
                    GsonHelper.getAsFloat(o, "x"), GsonHelper.getAsFloat(o, "y"), GsonHelper.getAsFloat(o, "z")));
            default -> throw new IllegalArgumentException("Unknown lookAt type '" + type + "' — expected 'entity' or 'position'");
        };
    }

    private static void parseActor(CutsceneDefinition.Builder builder, JsonObject actor, boolean seconds) {
        String binding = GsonHelper.getAsString(actor, "binding");
        builder.actor(binding, track -> {
            if (GsonHelper.getAsBoolean(actor, "authoritative", false)) {
                track.authoritative();
            }
            for (JsonElement e : GsonHelper.getAsJsonArray(actor, "position", new JsonArray())) {
                JsonObject o = e.getAsJsonObject();
                track.position(ticks(o, "tick", seconds),
                        pos(GsonHelper.getAsFloat(o, "x"), GsonHelper.getAsFloat(o, "y"), GsonHelper.getAsFloat(o, "z")));
            }
            for (JsonElement e : GsonHelper.getAsJsonArray(actor, "rotation", new JsonArray())) {
                JsonObject o = e.getAsJsonObject();
                track.rotation(ticks(o, "tick", seconds),
                        rot(GsonHelper.getAsFloat(o, "yaw"), GsonHelper.getAsFloat(o, "pitch")));
            }
            for (JsonElement e : GsonHelper.getAsJsonArray(actor, "visible", new JsonArray())) {
                JsonObject o = e.getAsJsonObject();
                track.visible(ticks(o, "tick", seconds), GsonHelper.getAsBoolean(o, "value"));
            }
        });
    }

    private static void parseSubtitle(CutsceneDefinition.Builder builder, JsonObject o, boolean seconds) {
        String text = GsonHelper.getAsString(o, "text");
        int start = ticks(o, "start", seconds);
        int duration = ticks(o, "duration", seconds);
        String speaker = hasNonNull(o, "speaker") ? GsonHelper.getAsString(o, "speaker") : null;
        int fadeIn = ticks(o, "fadeIn", 0, seconds);
        int fadeOut = ticks(o, "fadeOut", 0, seconds);
        int color = hasNonNull(o, "color") ? parseColor(GsonHelper.getAsString(o, "color")) : 0xFFFFFF;
        Subtitle.Position position = hasNonNull(o, "position")
                ? Subtitle.Position.valueOf(GsonHelper.getAsString(o, "position")) : Subtitle.Position.BOTTOM;
        builder.subtitle(text, start, duration, speaker, fadeIn, fadeOut, color, position);
    }

    private static void parseSound(CutsceneDefinition.Builder builder, JsonObject o, boolean seconds) {
        int tick = ticks(o, "tick", seconds);
        SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation(GsonHelper.getAsString(o, "sound")));
        if (sound == null) {
            EngineLog.channel("Cinematic").warn("Unknown sound id '{}' in a cutscene, cue skipped", GsonHelper.getAsString(o, "sound", ""));
            return;
        }
        float volume = GsonHelper.getAsFloat(o, "volume", 1f);
        float pitch = GsonHelper.getAsFloat(o, "pitch", 1f);
        if (hasNonNull(o, "position")) {
            JsonObject p = o.getAsJsonObject("position");
            builder.sound(tick, sound, volume, pitch,
                    new Vector3f(GsonHelper.getAsFloat(p, "x"), GsonHelper.getAsFloat(p, "y"), GsonHelper.getAsFloat(p, "z")));
        } else {
            builder.sound(tick, sound, volume, pitch);
        }
    }

    private static void parseFade(CutsceneDefinition.Builder builder, JsonObject o, boolean seconds) {
        int start = ticks(o, "start", seconds);
        int duration = ticks(o, "duration", seconds);
        int color = hasNonNull(o, "color") ? parseColor(GsonHelper.getAsString(o, "color")) : 0x000000;
        float from = GsonHelper.getAsFloat(o, "from");
        float to = GsonHelper.getAsFloat(o, "to");
        builder.fade(start, duration, color, from, to);
    }

    private static int parseColor(String hex) {
        String cleaned = hex.startsWith("#") ? hex.substring(1) : hex;
        return Integer.parseInt(cleaned, 16);
    }
}

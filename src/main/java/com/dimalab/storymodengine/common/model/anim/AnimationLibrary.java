package com.dimalab.storymodengine.common.model.anim;

import com.dimalab.storymodengine.common.cinematic.curve.CurveChannel;
import com.dimalab.storymodengine.common.cinematic.curve.CurveJson;
import com.dimalab.storymodengine.common.cinematic.curve.CurveKey;
import com.dimalab.storymodengine.common.model.AnimationClip;
import com.dimalab.storymodengine.common.model.AnimationData;
import com.dimalab.storymodengine.common.model.ClipMeta;
import com.dimalab.storymodengine.common.model.ModelDefinition;
import com.dimalab.storymodengine.common.model.ModelNode;
import com.dimalab.storymodengine.common.model.track.QuatTrack;
import com.dimalab.storymodengine.common.model.track.Vec3Track;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

public final class AnimationLibrary {

    public static final String EXTENSION = ".smeanim";
    public static final String DIRECTORY = "storymodengine/animations/";
    public static final int FORMAT = 1;

    private static final float BAKE_RATE = 60f;

    public record BoneCurves(CurveChannel rx, CurveChannel ry, CurveChannel rz,
                             CurveChannel tx, CurveChannel ty, CurveChannel tz) {

        public boolean hasRotation() {
            return !rx.isEmpty() || !ry.isEmpty() || !rz.isEmpty();
        }

        public boolean hasTranslation() {
            return !tx.isEmpty() || !ty.isEmpty() || !tz.isEmpty();
        }

        public Quaternionf rotationAt(float time) {
            return euler(rx.sample(time, 0f), ry.sample(time, 0f), rz.sample(time, 0f));
        }

        public Vector3f translationAt(float time) {
            return new Vector3f(tx.sample(time, 0f), ty.sample(time, 0f), tz.sample(time, 0f));
        }
    }

    public record Clip(String name, float duration, boolean loop, Map<String, BoneCurves> bones, ClipMeta meta) {
    }

    private final ResourceLocation id;
    private final Map<String, Clip> clips;

    public AnimationLibrary(ResourceLocation id, Map<String, Clip> clips) {
        this.id = id;
        this.clips = Collections.unmodifiableMap(new LinkedHashMap<>(clips));
    }

    public ResourceLocation id() {
        return id;
    }

    public Map<String, Clip> clips() {
        return clips;
    }

    public static ResourceLocation fileFor(ResourceLocation libraryId) {
        return new ResourceLocation(libraryId.getNamespace(), DIRECTORY + libraryId.getPath() + EXTENSION);
    }

    public static Quaternionf euler(float xDegrees, float yDegrees, float zDegrees) {
        return new Quaternionf()
                .rotateZ((float) Math.toRadians(zDegrees))
                .rotateY((float) Math.toRadians(yDegrees))
                .rotateX((float) Math.toRadians(xDegrees));
    }

    public static AnimationLibrary parse(ResourceLocation id, JsonObject root) {
        Map<String, Clip> clips = new LinkedHashMap<>();
        JsonObject clipsJson = root.has("clips") && root.get("clips").isJsonObject() ? root.getAsJsonObject("clips") : new JsonObject();
        for (Map.Entry<String, JsonElement> entry : clipsJson.entrySet()) {
            if (!entry.getValue().isJsonObject()) {
                continue;
            }
            clips.put(entry.getKey(), parseClip(entry.getKey(), entry.getValue().getAsJsonObject()));
        }
        return new AnimationLibrary(id, clips);
    }

    public static Clip parseClip(String name, JsonObject json) {
        Map<String, BoneCurves> bones = new LinkedHashMap<>();
        JsonObject bonesJson = json.has("bones") && json.get("bones").isJsonObject() ? json.getAsJsonObject("bones") : new JsonObject();
        float lastKey = 0f;
        for (Map.Entry<String, JsonElement> entry : bonesJson.entrySet()) {
            if (!entry.getValue().isJsonObject()) {
                continue;
            }
            JsonObject bone = entry.getValue().getAsJsonObject();
            JsonObject rotation = bone.has("rotation") && bone.get("rotation").isJsonObject() ? bone.getAsJsonObject("rotation") : null;
            JsonObject translation = bone.has("translation") && bone.get("translation").isJsonObject() ? bone.getAsJsonObject("translation") : null;
            BoneCurves curves = new BoneCurves(
                    CurveJson.channel(rotation, "x"), CurveJson.channel(rotation, "y"), CurveJson.channel(rotation, "z"),
                    CurveJson.channel(translation, "x"), CurveJson.channel(translation, "y"), CurveJson.channel(translation, "z"));
            for (CurveChannel channel : new CurveChannel[]{curves.rx(), curves.ry(), curves.rz(), curves.tx(), curves.ty(), curves.tz()}) {
                for (CurveKey key : channel.keys) {
                    lastKey = Math.max(lastKey, key.time);
                }
            }
            bones.put(entry.getKey(), curves);
        }
        float duration = json.has("duration") ? json.get("duration").getAsFloat() : lastKey;
        boolean loop = json.has("loop") && json.get("loop").getAsBoolean();
        ClipMeta meta = json.has("meta") && json.get("meta").isJsonObject() ? parseMeta(json.getAsJsonObject("meta")) : ClipMeta.NONE;
        return new Clip(name, Math.max(duration, 1f / BAKE_RATE), loop, bones, meta);
    }

    public static ClipMeta parseMeta(JsonObject json) {
        float stride = json.has("stride") ? json.get("stride").getAsFloat() : 0f;
        float speed = json.has("speed") ? json.get("speed").getAsFloat() : 0f;
        Map<String, Float> markers = new LinkedHashMap<>();
        if (json.has("markers") && json.get("markers").isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("markers").entrySet()) {
                if (entry.getValue().isJsonPrimitive()) {
                    markers.put(entry.getKey(), entry.getValue().getAsFloat());
                }
            }
        }
        Map<String, CurveChannel> curves = new LinkedHashMap<>();
        if (json.has("curves") && json.get("curves").isJsonObject()) {
            JsonObject curvesJson = json.getAsJsonObject("curves");
            for (String key : curvesJson.keySet()) {
                curves.put(key, CurveJson.channel(curvesJson, key));
            }
        }
        return new ClipMeta(stride, speed, markers, curves);
    }

    public static AnimationClip bake(Clip clip, ModelDefinition definition) {
        Map<Integer, AnimationData> nodes = new LinkedHashMap<>();
        for (Map.Entry<String, BoneCurves> entry : clip.bones().entrySet()) {
            ModelNode node = definition.nodeByName(entry.getKey());
            if (node == null) {
                continue;
            }
            BoneCurves curves = entry.getValue();
            if (!curves.hasRotation() && !curves.hasTranslation()) {
                continue;
            }
            float[] times = sampleTimes(clip.duration(), curves);
            AnimationData data = new AnimationData();
            if (curves.hasRotation()) {
                Quaternionf[] values = new Quaternionf[times.length];
                for (int i = 0; i < times.length; i++) {
                    values[i] = curves.rotationAt(times[i]);
                }
                data.rotation = new QuatTrack(times, values, false);
            }
            if (curves.hasTranslation()) {
                Vector3f[] values = new Vector3f[times.length];
                for (int i = 0; i < times.length; i++) {
                    values[i] = curves.translationAt(times[i]);
                }
                data.translation = new Vec3Track(times, values, false);
            }
            nodes.put(node.index(), data);
        }
        return new AnimationClip(clip.name(), nodes, clip.duration(), clip.loop(), clip.meta());
    }

    private static float[] sampleTimes(float duration, BoneCurves curves) {
        TreeSet<Float> times = new TreeSet<>();
        int steps = Math.max(1, (int) Math.ceil(duration * BAKE_RATE));
        for (int i = 0; i <= steps; i++) {
            times.add(Math.min(duration, i / BAKE_RATE));
        }
        for (CurveChannel channel : new CurveChannel[]{curves.rx(), curves.ry(), curves.rz(), curves.tx(), curves.ty(), curves.tz()}) {
            for (CurveKey key : channel.keys) {
                if (key.time >= 0f && key.time <= duration) {
                    times.add(key.time);
                }
            }
        }
        float[] out = new float[times.size()];
        int index = 0;
        for (Float time : times) {
            out[index++] = time;
        }
        return out;
    }
}

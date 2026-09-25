package com.dimalab.storymodengine.common.world;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.LinkedHashMap;
import java.util.Map;

public final class WorldSettingsData extends SavedData {

    private static final String DATA_NAME = "storymodengine_world_settings";
    public static final double MIN_SPEED = 0.0;
    public static final double MAX_SPEED = 50.0;
    public static final int MAX_PRESETS = 64;

    private double timeSpeed = 1.0;
    private float windAngle;
    private float windStrength;
    private float windGust = 0.3f;
    private double timeAccumulator;
    private final Map<String, CompoundTag> presets = new LinkedHashMap<>();

    public static WorldSettingsData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(WorldSettingsData::load, WorldSettingsData::new, DATA_NAME);
    }

    public double timeSpeed() {
        return timeSpeed;
    }

    public void setTimeSpeed(double speed) {
        double clamped = Double.isFinite(speed) ? Mth.clamp(speed, MIN_SPEED, MAX_SPEED) : 1.0;
        if (clamped != timeSpeed) {
            timeSpeed = clamped;
            timeAccumulator = 0;
            setDirty();
        }
    }

    public long consumeExtraTicks() {
        timeAccumulator += timeSpeed - 1.0;
        long whole = (long) timeAccumulator;
        timeAccumulator -= whole;
        return whole;
    }

    public float windAngle() {
        return windAngle;
    }

    public float windStrength() {
        return windStrength;
    }

    public float windGust() {
        return windGust;
    }

    public boolean setWind(float angle, float strength, float gust) {
        float a = Float.isFinite(angle) ? Mth.wrapDegrees(angle) : 0f;
        float s = Float.isFinite(strength) ? Mth.clamp(strength, 0f, 30f) : 0f;
        float g = Float.isFinite(gust) ? Mth.clamp(gust, 0f, 1f) : 0.3f;
        if (a == windAngle && s == windStrength && g == windGust) {
            return false;
        }
        windAngle = a;
        windStrength = s;
        windGust = g;
        setDirty();
        return true;
    }

    public Map<String, CompoundTag> presets() {
        return presets;
    }

    public boolean putPreset(String name, CompoundTag data) {
        if (!presets.containsKey(name) && presets.size() >= MAX_PRESETS) {
            return false;
        }
        presets.put(name, data.copy());
        setDirty();
        return true;
    }

    public void removePreset(String name) {
        if (presets.remove(name) != null) {
            setDirty();
        }
    }

    private static WorldSettingsData load(CompoundTag tag) {
        WorldSettingsData data = new WorldSettingsData();
        data.timeSpeed = tag.contains("TimeSpeed") ? Mth.clamp(tag.getDouble("TimeSpeed"), MIN_SPEED, MAX_SPEED) : 1.0;
        data.windAngle = tag.getFloat("WindAngle");
        data.windStrength = Mth.clamp(tag.getFloat("WindStrength"), 0f, 30f);
        data.windGust = tag.contains("WindGust") ? Mth.clamp(tag.getFloat("WindGust"), 0f, 1f) : 0.3f;
        CompoundTag presets = tag.getCompound("Presets");
        for (String name : presets.getAllKeys()) {
            data.presets.put(name, presets.getCompound(name));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putDouble("TimeSpeed", timeSpeed);
        tag.putFloat("WindAngle", windAngle);
        tag.putFloat("WindStrength", windStrength);
        tag.putFloat("WindGust", windGust);
        CompoundTag list = new CompoundTag();
        for (Map.Entry<String, CompoundTag> entry : presets.entrySet()) {
            list.put(entry.getKey(), entry.getValue().copy());
        }
        tag.put("Presets", list);
        return tag;
    }
}

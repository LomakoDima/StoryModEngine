package com.dimalab.storymodengine.common.actor;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

import java.util.List;

public record ActorProp(String key, String label, Type type, Object defaultValue, double min, double max, List<String> choices) {

    public enum Type { INT, FLOAT, BOOL, CHOICE, STRING, TEXT, SOUND, PARTICLE, VFX, PARAMS, VIDEO }

    public static ActorProp integer(String key, String label, int value, int min, int max) {
        return new ActorProp(key, label, Type.INT, value, min, max, List.of());
    }

    public static ActorProp decimal(String key, String label, double value, double min, double max) {
        return new ActorProp(key, label, Type.FLOAT, value, min, max, List.of());
    }

    public static ActorProp bool(String key, String label, boolean value) {
        return new ActorProp(key, label, Type.BOOL, value, 0, 1, List.of());
    }

    public static ActorProp choice(String key, String label, String value, List<String> choices) {
        return new ActorProp(key, label, Type.CHOICE, value, 0, 0, choices);
    }

    public static ActorProp string(String key, String label, String value) {
        return new ActorProp(key, label, Type.STRING, value, 0, 0, List.of());
    }

    public static ActorProp text(String key, String label, String value) {
        return new ActorProp(key, label, Type.TEXT, value, 0, 0, List.of());
    }

    public static ActorProp sound(String key, String label, String value) {
        return new ActorProp(key, label, Type.SOUND, value, 0, 0, List.of());
    }

    public static ActorProp particle(String key, String label, String value) {
        return new ActorProp(key, label, Type.PARTICLE, value, 0, 0, List.of());
    }

    public static ActorProp vfx(String key, String label, String value) {
        return new ActorProp(key, label, Type.VFX, value, 0, 0, List.of());
    }

    public static ActorProp video(String key, String label, String value) {
        return new ActorProp(key, label, Type.VIDEO, value, 0, 0, List.of());
    }

    public static ActorProp params(String key, String label) {
        return new ActorProp(key, label, Type.PARAMS, "", 0, 0, List.of());
    }

    public void writeDefault(CompoundTag tag) {
        switch (type) {
            case INT -> tag.putInt(key, (Integer) defaultValue);
            case FLOAT -> tag.putDouble(key, ((Number) defaultValue).doubleValue());
            case BOOL -> tag.putBoolean(key, (Boolean) defaultValue);
            case PARAMS -> tag.put(key, new CompoundTag());
            default -> tag.putString(key, (String) defaultValue);
        }
    }

    public void sanitize(CompoundTag source, CompoundTag target) {
        if (!source.contains(key)) {
            writeDefault(target);
            return;
        }
        switch (type) {
            case INT -> target.putInt(key, Mth.clamp(source.getInt(key), (int) min, (int) max));
            case FLOAT -> {
                double value = source.getDouble(key);
                target.putDouble(key, Double.isFinite(value) ? Mth.clamp(value, min, max) : ((Number) defaultValue).doubleValue());
            }
            case BOOL -> target.putBoolean(key, source.getBoolean(key));
            case CHOICE -> {
                String value = source.getString(key);
                target.putString(key, choices.contains(value) ? value : (String) defaultValue);
            }
            case TEXT -> target.putString(key, limit(source.getString(key), 4000));
            case PARAMS -> target.put(key, sanitizeParams(source.getCompound(key)));
            default -> target.putString(key, limit(source.getString(key), 256));
        }
    }

    private static CompoundTag sanitizeParams(CompoundTag source) {
        CompoundTag result = new CompoundTag();
        int count = 0;
        for (String name : source.getAllKeys()) {
            if (count >= 32 || name.isEmpty() || name.length() > 64) {
                continue;
            }
            double value = source.getDouble(name);
            if (Double.isFinite(value)) {
                result.putDouble(name, value);
                count++;
            }
        }
        return result;
    }

    private static String limit(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }
}

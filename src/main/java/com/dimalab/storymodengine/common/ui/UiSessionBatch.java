package com.dimalab.storymodengine.common.ui;

import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/** The mutation surface handed to a {@link UiSession#edit} block — see that method for why batching exists. */
public final class UiSessionBatch {

    private final CompoundTag patch = new CompoundTag();
    private final List<String> removed = new ArrayList<>();

    UiSessionBatch() {
    }

    public void put(String key, Tag value) {
        patch.put(key, value);
        removed.remove(key);
    }

    public void putString(String key, String value) {
        put(key, StringTag.valueOf(value));
    }

    public void putInt(String key, int value) {
        put(key, IntTag.valueOf(value));
    }

    public void putFloat(String key, float value) {
        put(key, FloatTag.valueOf(value));
    }

    public void putBoolean(String key, boolean value) {
        put(key, ByteTag.valueOf(value));
    }

    public void remove(String key) {
        patch.remove(key);
        removed.add(key);
    }

    boolean isEmpty() {
        return patch.isEmpty() && removed.isEmpty();
    }

    CompoundTag patch() {
        return patch;
    }

    List<String> removed() {
        return removed;
    }
}

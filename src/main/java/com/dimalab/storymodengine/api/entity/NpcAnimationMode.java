package com.dimalab.storymodengine.api.entity;

public enum NpcAnimationMode {

    ONCE,

    FREEZE,

    LOOP;

    public static NpcAnimationMode byOrdinal(int ordinal) {
        NpcAnimationMode[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : LOOP;
    }
}

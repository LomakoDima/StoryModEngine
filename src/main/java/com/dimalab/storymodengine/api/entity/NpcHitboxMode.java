package com.dimalab.storymodengine.api.entity;

public enum NpcHitboxMode {

    PUSHABLE,

    SOLID,

    GHOST;

    public static NpcHitboxMode byOrdinal(int ordinal) {
        NpcHitboxMode[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : PUSHABLE;
    }
}

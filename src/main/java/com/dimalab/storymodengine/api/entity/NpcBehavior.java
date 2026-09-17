package com.dimalab.storymodengine.api.entity;

public enum NpcBehavior {

    PASSIVE,

    HOSTILE,

    STATIONARY;

    public static NpcBehavior byOrdinal(int ordinal) {
        NpcBehavior[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : PASSIVE;
    }
}

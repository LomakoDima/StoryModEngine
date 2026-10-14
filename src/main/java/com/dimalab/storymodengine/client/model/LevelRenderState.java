package com.dimalab.storymodengine.client.model;

public final class LevelRenderState {

    private static int depth;

    private LevelRenderState() {
    }

    public static void enter() {
        depth++;
    }

    public static void exit() {
        if (depth > 0) {
            depth--;
        }
    }

    public static boolean active() {
        return depth > 0;
    }
}

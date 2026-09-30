package com.dimalab.storymodengine.common.cinematic.anchor;

public record CutsceneOrigin(float x, float y, float z, float yaw) {

    public static final CutsceneOrigin IDENTITY = new CutsceneOrigin(0f, 0f, 0f, 0f);

    public CutsceneFrame frame() {
        return new CutsceneFrame(x, y, z, yaw);
    }
}

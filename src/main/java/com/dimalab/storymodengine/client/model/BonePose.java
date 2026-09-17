package com.dimalab.storymodengine.client.model;

import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class BonePose {

    public Vector3f translation;
    public Quaternionf rotation;
    public Vector3f scale;

    public boolean isEmpty() {
        return translation == null && rotation == null && scale == null;
    }
}

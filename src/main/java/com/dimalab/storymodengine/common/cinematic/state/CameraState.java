package com.dimalab.storymodengine.common.cinematic.state;

import org.joml.Quaternionf;
import org.joml.Vector3f;

public record CameraState(Vector3f position, Quaternionf rotation, float fov, float roll) {
}

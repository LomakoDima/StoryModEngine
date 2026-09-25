package com.dimalab.storymodengine.common.editor.scene;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.UUID;

public record EditorTransformEntry(UUID uuid, double x, double y, double z, float yaw, float pitch, Quaternionf rotation, Vector3f scale) {
}

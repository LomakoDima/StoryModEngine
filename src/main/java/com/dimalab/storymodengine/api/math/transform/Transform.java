package com.dimalab.storymodengine.api.math.transform;

import com.mojang.math.Transformation;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public record Transform(Vector3f translation, Quaternionf rotation, Vector3f scale) {

    public static final Transform IDENTITY = new Transform(new Vector3f(), new Quaternionf(), new Vector3f(1, 1, 1));

    public static Transform of(Vector3f translation, Quaternionf rotation, Vector3f scale) {
        return new Transform(translation, rotation, scale);
    }

    public static Transform translation(Vector3f translation) {
        return new Transform(translation, new Quaternionf(), new Vector3f(1, 1, 1));
    }

    public static Transform rotation(Quaternionf rotation) {
        return new Transform(new Vector3f(), rotation, new Vector3f(1, 1, 1));
    }

    public static Transform scaling(Vector3f scale) {
        return new Transform(new Vector3f(), new Quaternionf(), scale);
    }

    public Transformation toMojang() {
        return new Transformation(new Vector3f(translation), new Quaternionf(rotation), new Vector3f(scale), new Quaternionf());
    }

    public static Transform from(Transformation transformation) {
        return new Transform(
                new Vector3f(transformation.getTranslation()),
                new Quaternionf(transformation.getLeftRotation()),
                new Vector3f(transformation.getScale()));
    }

    public Matrix4f toMatrix() {
        return toMojang().getMatrix();
    }

    public Transform compose(Transform child) {
        return from(toMojang().compose(child.toMojang()));
    }

    public Transform inverse() {
        return from(toMojang().inverse());
    }
}

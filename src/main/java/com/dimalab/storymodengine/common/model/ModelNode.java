package com.dimalab.storymodengine.common.model;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public final class ModelNode {

    private final int index;
    private final String name;
    private final Vector3f bindTranslation;
    private final Quaternionf bindRotation;
    private final Vector3f bindScale;
    private final Mesh mesh;
    private final Skin skin;
    private final float[] defaultMorphWeights;
    private final List<ModelNode> children = new ArrayList<>();
    private ModelNode parent;

    public ModelNode(int index, String name, Vector3f bindTranslation, Quaternionf bindRotation, Vector3f bindScale, Mesh mesh, Skin skin) {
        this(index, name, bindTranslation, bindRotation, bindScale, mesh, skin, new float[0]);
    }

    public ModelNode(int index, String name, Vector3f bindTranslation, Quaternionf bindRotation, Vector3f bindScale, Mesh mesh, Skin skin, float[] defaultMorphWeights) {
        this.index = index;
        this.name = name;
        this.bindTranslation = bindTranslation;
        this.bindRotation = bindRotation;
        this.bindScale = bindScale;
        this.mesh = mesh;
        this.skin = skin;
        this.defaultMorphWeights = defaultMorphWeights;
    }

    public void addChild(ModelNode child) {
        children.add(child);
        child.parent = this;
    }

    public void replaceChild(ModelNode oldChild, ModelNode newChild) {
        int index = children.indexOf(oldChild);
        if (index < 0) {
            throw new IllegalArgumentException(oldChild + " is not a child of " + this);
        }
        children.set(index, newChild);
        newChild.parent = this;
    }

    public int index() {
        return index;
    }

    public String name() {
        return name;
    }

    public Vector3f bindTranslation() {
        return bindTranslation;
    }

    public Quaternionf bindRotation() {
        return bindRotation;
    }

    public Vector3f bindScale() {
        return bindScale;
    }

    public Mesh mesh() {
        return mesh;
    }

    public Skin skin() {
        return skin;
    }

    public float[] defaultMorphWeights() {
        return defaultMorphWeights;
    }

    public List<ModelNode> children() {
        return children;
    }

    public ModelNode parent() {
        return parent;
    }

    @Override
    public String toString() {
        return "ModelNode[" + index + " '" + name + "'" + (mesh != null ? " mesh" : "") + (skin != null ? " skin" : "") + "]";
    }
}

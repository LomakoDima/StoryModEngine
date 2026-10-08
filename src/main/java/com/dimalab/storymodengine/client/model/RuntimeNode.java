package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.common.model.ModelNode;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class RuntimeNode {

    private final ModelNode definition;
    private final RuntimeNode parent;
    private final List<RuntimeNode> children = new ArrayList<>();

    private final Vector3f translation = new Vector3f();
    private final Quaternionf rotation = new Quaternionf();
    private final Vector3f scale = new Vector3f(1f, 1f, 1f);
    private final float[] morphWeights;

    private final Matrix4f localMatrix = new Matrix4f();
    private final Matrix4f globalMatrix = new Matrix4f();

    private final String path;

    public RuntimeNode(ModelNode definition, RuntimeNode parent) {
        this.definition = definition;
        this.parent = parent;
        this.path = parent == null ? definition.name() : parent.path + "." + definition.name();
        this.morphWeights = definition.defaultMorphWeights().clone();
        resetPose();
        for (ModelNode child : definition.children()) {
            children.add(new RuntimeNode(child, this));
        }
    }

    public ModelNode definition() {
        return definition;
    }

    public RuntimeNode parent() {
        return parent;
    }

    public String name() {
        return definition.name();
    }

    public String path() {
        return path;
    }

    public List<RuntimeNode> children() {
        return children;
    }

    public Vector3f translation() {
        return translation;
    }

    public Quaternionf rotation() {
        return rotation;
    }

    public Vector3f scale() {
        return scale;
    }

    public float[] morphWeights() {
        return morphWeights;
    }

    public Matrix4f globalMatrix() {
        return globalMatrix;
    }

    public void resetPose() {
        translation.set(definition.bindTranslation());
        rotation.set(definition.bindRotation());
        scale.set(definition.bindScale());
        System.arraycopy(definition.defaultMorphWeights(), 0, morphWeights, 0, morphWeights.length);
    }

    public void resetPoseRecursive() {
        resetPose();
        for (RuntimeNode child : children) {
            child.resetPoseRecursive();
        }
    }

    public void updateHierarchy() {
        localMatrix.translationRotateScale(translation, rotation, scale);
        if (parent == null) {
            globalMatrix.set(localMatrix);
        } else {
            parent.globalMatrix.mul(localMatrix, globalMatrix);
        }
        for (RuntimeNode child : children) {
            child.updateHierarchy();
        }
    }

    public void updateHierarchyAt(Matrix4f global) {
        localMatrix.translationRotateScale(translation, rotation, scale);
        globalMatrix.set(global);
        for (RuntimeNode child : children) {
            child.updateHierarchy();
        }
    }

    public void index(Map<Integer, RuntimeNode> out) {
        out.put(definition.index(), this);
        for (RuntimeNode child : children) {
            child.index(out);
        }
    }
}

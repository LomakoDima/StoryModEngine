package com.dimalab.storymodengine.common.model.physics;

import com.dimalab.storymodengine.common.model.Mesh;
import com.dimalab.storymodengine.common.model.ModelDefinition;
import com.dimalab.storymodengine.common.model.ModelNode;
import com.dimalab.storymodengine.common.model.Primitive;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

public record ModelBounds(Vector3f min, Vector3f max) {

    public static final ModelBounds EMPTY = new ModelBounds(new Vector3f(), new Vector3f());

    public static ModelBounds of(ModelDefinition definition) {
        return accumulateAll(definition, node -> false);
    }

    public static ModelBounds footprint(ModelDefinition definition) {
        Set<String> excluded = Set.copyOf(definition.metadata().hitboxExcludeNodes());
        if (excluded.isEmpty()) {
            return of(definition);
        }
        return accumulateAll(definition, node -> excluded.contains(node.name()));
    }

    private static ModelBounds accumulateAll(ModelDefinition definition, Predicate<ModelNode> skip) {
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY);
        boolean[] any = {false};

        for (ModelNode root : definition.roots()) {
            accumulate(root, new Matrix4f(), min, max, any, skip);
        }
        return any[0] ? new ModelBounds(min, max) : EMPTY;
    }

    public static Map<Integer, ModelBounds> perNode(ModelDefinition definition) {
        Map<Integer, ModelBounds> result = new HashMap<>();
        for (ModelNode node : definition.allNodes()) {
            Mesh mesh = node.mesh();
            if (mesh == null) {
                continue;
            }
            Vector3f min = new Vector3f(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY);
            Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY);
            boolean any = false;
            Vector3f scratch = new Vector3f();
            for (Primitive primitive : mesh.primitives()) {
                float[] positions = primitive.vertices().positions();
                for (int i = 0; i + 2 < positions.length; i += 3) {
                    scratch.set(positions[i], positions[i + 1], positions[i + 2]);
                    min.min(scratch);
                    max.max(scratch);
                    any = true;
                }
            }
            if (any) {
                result.put(node.index(), new ModelBounds(min, max));
            }
        }
        return Map.copyOf(result);
    }

    private static void accumulate(ModelNode node, Matrix4f parentMatrix, Vector3f min, Vector3f max, boolean[] any, Predicate<ModelNode> skip) {
        if (skip.test(node)) {
            return;
        }
        Matrix4f local = new Matrix4f().translationRotateScale(node.bindTranslation(), node.bindRotation(), node.bindScale());
        Matrix4f global = parentMatrix.mul(local, new Matrix4f());

        Mesh mesh = node.mesh();
        if (mesh != null) {
            Vector3f scratch = new Vector3f();
            for (Primitive primitive : mesh.primitives()) {
                float[] positions = primitive.vertices().positions();
                for (int i = 0; i + 2 < positions.length; i += 3) {
                    scratch.set(positions[i], positions[i + 1], positions[i + 2]);
                    global.transformPosition(scratch);
                    min.min(scratch);
                    max.max(scratch);
                    any[0] = true;
                }
            }
        }
        for (ModelNode child : node.children()) {
            accumulate(child, global, min, max, any, skip);
        }
    }

    public boolean isEmpty() {
        return equals(EMPTY) || max.x < min.x || max.y < min.y || max.z < min.z;
    }

    public float sizeX() {
        return max.x - min.x;
    }

    public float sizeY() {
        return max.y - min.y;
    }

    public float sizeZ() {
        return max.z - min.z;
    }

    public Vector3f center(Vector3f dest) {
        return min.add(max, dest).mul(0.5f);
    }

    public EntityDimensions toEntityDimensions() {
        return toEntityDimensions(0f);
    }

    public EntityDimensions toEntityDimensions(float yawDegrees) {
        if (isEmpty()) {
            return EntityDimensions.fixed(0.5f, 0.5f);
        }
        double radians = Math.toRadians(yawDegrees);
        float cos = (float) Math.abs(Math.cos(radians));
        float sin = (float) Math.abs(Math.sin(radians));
        float alongX = sizeX() * cos + sizeZ() * sin;
        float alongZ = sizeX() * sin + sizeZ() * cos;
        return EntityDimensions.fixed(Math.max(alongX, alongZ), sizeY());
    }

    public AABB toWorldBox(double x, double y, double z) {
        float halfX = sizeX() * 0.5f;
        float halfZ = sizeZ() * 0.5f;
        return new AABB(x - halfX, y, z - halfZ, x + halfX, y + sizeY(), z + halfZ);
    }

    public AABB toWorldCullingBox(double x, double y, double z, float yawDegrees) {
        if (isEmpty()) {
            return new AABB(x, y, z, x, y, z);
        }
        Matrix4f transform = new Matrix4f()
                .translate((float) x, (float) y, (float) z)
                .rotateY((float) Math.toRadians(-yawDegrees));

        Vector3f corner = new Vector3f();
        Vector3f worldMin = new Vector3f(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY);
        Vector3f worldMax = new Vector3f(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY);
        for (int i = 0; i < 8; i++) {
            corner.set(
                    (i & 1) == 0 ? min.x : max.x,
                    (i & 2) == 0 ? min.y : max.y,
                    (i & 4) == 0 ? min.z : max.z);
            transform.transformPosition(corner);
            worldMin.min(corner);
            worldMax.max(corner);
        }
        return new AABB(worldMin.x, worldMin.y, worldMin.z, worldMax.x, worldMax.y, worldMax.z);
    }
}

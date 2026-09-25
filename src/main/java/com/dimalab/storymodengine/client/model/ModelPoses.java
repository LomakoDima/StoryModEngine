package com.dimalab.storymodengine.client.model;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

public final class ModelPoses {

    private static final long STALE_NANOS = 500_000_000L;
    private static final Map<Integer, Entry> ENTRIES = new HashMap<>();
    private static final Matrix4f VIEW_INVERSE = new Matrix4f();
    private static final Vector3f SCRATCH = new Vector3f();
    private static long lastSweep;

    private ModelPoses() {
    }

    public static final class Entry {
        private WeakReference<ModelInstance> instance = new WeakReference<>(null);
        private final Matrix4f relative = new Matrix4f();
        private double camX;
        private double camY;
        private double camZ;
        private long stamp;
        private long revision;

        public ModelInstance instance() {
            return instance.get();
        }

        public Matrix4f relative() {
            return relative;
        }

        public double camX() {
            return camX;
        }

        public double camY() {
            return camY;
        }

        public double camZ() {
            return camZ;
        }

        public long revision() {
            return revision;
        }

        public boolean fresh() {
            return System.nanoTime() - stamp < STALE_NANOS && instance.get() != null;
        }

        public void toWorld(Vector3f modelPoint, Vector3d out) {
            relative.transformPosition(modelPoint, SCRATCH);
            out.set(camX + SCRATCH.x, camY + SCRATCH.y, camZ + SCRATCH.z);
        }
    }

    public static void record(Entity entity, ModelInstance instance, Matrix4f pose) {
        if (entity == null || instance == null || UiModelRenderContext.isActive() || IrisCompat.isRenderingShadowPass()) {
            return;
        }
        Entry entry = ENTRIES.computeIfAbsent(entity.getId(), id -> new Entry());
        if (entry.instance.get() != instance) {
            entry.instance = new WeakReference<>(instance);
        }
        VIEW_INVERSE.set(RenderSystem.getInverseViewRotationMatrix());
        entry.relative.set(VIEW_INVERSE).mul(pose);
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        entry.camX = camera.x;
        entry.camY = camera.y;
        entry.camZ = camera.z;
        entry.stamp = System.nanoTime();
        entry.revision++;
        sweep(entry.stamp);
    }

    private static void sweep(long now) {
        if (now - lastSweep < 2_000_000_000L) {
            return;
        }
        lastSweep = now;
        Iterator<Entry> iterator = ENTRIES.values().iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next();
            if (now - entry.stamp > STALE_NANOS * 10 || entry.instance.get() == null) {
                iterator.remove();
            }
        }
    }

    public static Entry entry(int entityId) {
        Entry entry = ENTRIES.get(entityId);
        return entry != null && entry.fresh() ? entry : null;
    }

    public static RuntimeNode findNode(ModelInstance instance, String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        RuntimeNode node = instance.nodesByName().get(name);
        if (node != null) {
            return node;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, RuntimeNode> candidate : instance.nodesByName().entrySet()) {
            if (candidate.getKey().toLowerCase(Locale.ROOT).equals(lower)) {
                return candidate.getValue();
            }
        }
        for (RuntimeNode candidate : instance.nodesByIndex().values()) {
            if (candidate.path().equals(name) || candidate.path().endsWith("/" + name)) {
                return candidate;
            }
        }
        return null;
    }

    public static boolean boneWorld(int entityId, String bone, Vector3d out) {
        Entry entry = entry(entityId);
        if (entry == null) {
            return false;
        }
        ModelInstance instance = entry.instance();
        RuntimeNode node = instance == null ? null : findNode(instance, bone);
        if (node == null) {
            return false;
        }
        Vector3f local = node.globalMatrix().getTranslation(new Vector3f());
        entry.toWorld(local, out);
        return true;
    }

    public static void clear() {
        ENTRIES.clear();
    }
}

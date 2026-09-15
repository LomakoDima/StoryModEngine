package com.dimalab.storymodengine.common.entity.custom;

import com.dimalab.storymodengine.common.model.physics.ModelBounds;
import com.dimalab.storymodengine.common.model.physics.ModelPhysics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * A glTF model existing as a real, solid object in the world: you collide with it, you can look at
 * it, and the server agrees you can't walk through it.
 *
 * <p><b>Only the model's name crosses the network</b> — never geometry. Both sides already have the
 * file (it ships in the mod jar), so a synced string is enough for the client to know what to draw
 * and for the server to know how big it is. That's the same principle {@code DialogueStepPacket}
 * already follows: send the id, not the content.
 *
 * <p><b>A full transform.</b> Besides its position, a prop carries a rotation (any axis) and a per-axis scale, both
 * synced — what the transform gizmo edits ({@code client.editor.gizmo.PropGizmo}). They apply about the prop's pivot: the
 * bottom-centre of the model's bind-pose extent, which sits at the entity position.
 *
 * <p><b>Collision is a single world-axis-aligned box.</b> Vanilla entities have no multi-box, mesh or rotated collision
 * in 1.20.1, so the box is the one that contains the turned and scaled footprint (see {@link ModelPhysics#footprint},
 * which — as for {@code NpcEntity} — leaves out whatever node subtrees the model's {@code .smemeta} names in
 * {@code hitboxExcludeNodes}), built from its 8 corners in {@link #makeBoundingBox()}. It follows the bind pose, not the
 * current animation: a hitbox that resized while a model animated would read as broken collision. Shaped, per-part
 * collision is only possible for blocks — see {@code model.block.ModelBlock}.
 */
public class ModelEntity extends Entity {

    private static final EntityDataAccessor<String> MODEL_NAME =
            SynchedEntityData.defineId(ModelEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Quaternionf> MODEL_ROTATION =
            SynchedEntityData.defineId(ModelEntity.class, EntityDataSerializers.QUATERNION);
    private static final EntityDataAccessor<Vector3f> MODEL_SCALE =
            SynchedEntityData.defineId(ModelEntity.class, EntityDataSerializers.VECTOR3);

    public static final float MIN_SCALE = 0.01f;
    public static final float MAX_SCALE = 100f;

    /** The collision footprint; {@code null} until set — vanilla builds the first box from inside the {@code Entity} constructor. */
    private ModelBounds footprint = ModelBounds.EMPTY;
    /** The whole model's extent, whose bottom-centre is the pivot the renderer and the box both use. */
    private ModelBounds extent = ModelBounds.EMPTY;

    public ModelEntity(EntityType<? extends ModelEntity> entityType, Level level) {
        super(entityType, level);
        this.blocksBuilding = true;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(MODEL_NAME, "");
        this.entityData.define(MODEL_ROTATION, new Quaternionf());
        this.entityData.define(MODEL_SCALE, new Vector3f(1f, 1f, 1f));
    }

    public String modelName() {
        return this.entityData.get(MODEL_NAME);
    }

    public void setModelName(String name) {
        this.entityData.set(MODEL_NAME, name);
        refreshModelBounds();
    }

    /** A copy of the prop's rotation about its pivot. */
    public Quaternionf modelRotation() {
        return new Quaternionf(this.entityData.get(MODEL_ROTATION));
    }

    /** Sets the rotation (normalised); a non-finite quaternion is ignored. */
    public void setModelRotation(Quaternionfc rotation) {
        Quaternionf normalized = new Quaternionf(rotation);
        if (!Float.isFinite(normalized.x) || !Float.isFinite(normalized.y) || !Float.isFinite(normalized.z) || !Float.isFinite(normalized.w)
                || normalized.lengthSquared() < 1.0e-8f) {
            return;
        }
        this.entityData.set(MODEL_ROTATION, normalized.normalize());
        refreshBox();
    }

    /** A copy of the prop's per-axis scale. */
    public Vector3f modelScale() {
        return new Vector3f(this.entityData.get(MODEL_SCALE));
    }

    /** Sets the scale, each axis clamped to {@link #MIN_SCALE}..{@link #MAX_SCALE}; a non-finite scale is ignored. */
    public void setModelScale(Vector3fc scale) {
        if (!Float.isFinite(scale.x()) || !Float.isFinite(scale.y()) || !Float.isFinite(scale.z())) {
            return;
        }
        this.entityData.set(MODEL_SCALE, new Vector3f(
                Mth.clamp(scale.x(), MIN_SCALE, MAX_SCALE),
                Mth.clamp(scale.y(), MIN_SCALE, MAX_SCALE),
                Mth.clamp(scale.z(), MIN_SCALE, MAX_SCALE)));
        refreshBox();
    }

    /** The rotation that faces a prop the way a plain yaw used to — what props saved before they had a full rotation get. */
    public static Quaternionf yawRotation(float yawDegrees) {
        return new Quaternionf().rotateY((float) Math.toRadians(-Mth.wrapDegrees(yawDegrees)));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        // The client learns the model name only when this arrives, so that's when its hitbox is known.
        if (MODEL_NAME.equals(key)) {
            refreshModelBounds();
        } else if (MODEL_ROTATION.equals(key) || MODEL_SCALE.equals(key)) {
            refreshBox();
        }
    }

    private void refreshModelBounds() {
        String name = modelName();
        if (name.isEmpty()) {
            return;
        }
        ModelBounds resolvedFootprint = ModelPhysics.footprint(name);
        if (!resolvedFootprint.isEmpty()) {
            this.footprint = resolvedFootprint;
            ModelBounds resolvedExtent = ModelPhysics.bounds(name);
            this.extent = resolvedExtent.isEmpty() ? resolvedFootprint : resolvedExtent;
            refreshDimensions();
            refreshBox();
        }
    }

    /**
     * Rebuilds the box straight from the transform. Deliberately not {@code refreshDimensions()} on every change: that
     * can nudge a grown entity out of blocks it now overlaps, and a prop being posed has to stay exactly where it is put.
     */
    private void refreshBox() {
        setBoundingBox(makeBoundingBox());
    }

    @Override
    protected AABB makeBoundingBox() {
        if (footprint == null || footprint.isEmpty()) {
            return super.makeBoundingBox();
        }
        return transformedBox(footprint, extent, this.entityData.get(MODEL_ROTATION), this.entityData.get(MODEL_SCALE),
                getX(), getY(), getZ());
    }

    /**
     * The world box containing {@code footprint} turned by {@code rotation} and scaled by {@code scale} about the pivot —
     * the bottom-centre of {@code pivotExtent} — with that pivot at {@code (x, y, z)}.
     */
    public static AABB transformedBox(ModelBounds footprint, ModelBounds pivotExtent, Quaternionfc rotation, Vector3fc scale,
                                      double x, double y, double z) {
        float pivotX = (pivotExtent.min().x + pivotExtent.max().x) * 0.5f;
        float pivotY = pivotExtent.min().y;
        float pivotZ = (pivotExtent.min().z + pivotExtent.max().z) * 0.5f;
        Vector3f corner = new Vector3f();
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < 8; i++) {
            corner.set(
                    ((i & 1) == 0 ? footprint.min().x : footprint.max().x) - pivotX,
                    ((i & 2) == 0 ? footprint.min().y : footprint.max().y) - pivotY,
                    ((i & 4) == 0 ? footprint.min().z : footprint.max().z) - pivotZ);
            corner.mul(scale).rotate(rotation);
            minX = Math.min(minX, corner.x);
            minY = Math.min(minY, corner.y);
            minZ = Math.min(minZ, corner.z);
            maxX = Math.max(maxX, corner.x);
            maxY = Math.max(maxY, corner.y);
            maxZ = Math.max(maxZ, corner.z);
        }
        return new AABB(x + minX, y + minY, z + minZ, x + maxX, y + maxY, z + maxZ);
    }

    /** Width and height of the transformed box — the box itself comes from {@link #makeBoundingBox()}. */
    @Override
    public EntityDimensions getDimensions(Pose pose) {
        if (footprint == null || footprint.isEmpty()) {
            return super.getDimensions(pose);
        }
        AABB box = transformedBox(footprint, extent, this.entityData.get(MODEL_ROTATION), this.entityData.get(MODEL_SCALE), 0, 0, 0);
        return EntityDimensions.fixed((float) Math.max(box.getXsize(), box.getZsize()), (float) box.getYsize());
    }

    /** What makes the player actually bump into this rather than walk through it — the same opt-in boats and shulkers use. */
    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean isPickable() {
        return !this.isRemoved();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        // A static prop: no AI, no physics integration beyond staying put. Gravity is deliberately
        // not applied — a display object should stay exactly where it was placed.
        this.setDeltaMovement(Vec3.ZERO);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("ModelName")) {
            setModelName(tag.getString("ModelName"));
        }
        ListTag rotation = tag.getList("ModelRotation", Tag.TAG_FLOAT);
        if (rotation.size() == 4) {
            setModelRotation(new Quaternionf(rotation.getFloat(0), rotation.getFloat(1), rotation.getFloat(2), rotation.getFloat(3)));
        } else {
            // Saved before props had a full rotation: its yaw (already loaded by Entity.load) was the whole of it.
            setModelRotation(yawRotation(getYRot()));
        }
        ListTag scale = tag.getList("ModelScale", Tag.TAG_FLOAT);
        if (scale.size() == 3) {
            setModelScale(new Vector3f(scale.getFloat(0), scale.getFloat(1), scale.getFloat(2)));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("ModelName", modelName());
        Quaternionf rotation = this.entityData.get(MODEL_ROTATION);
        tag.put("ModelRotation", newFloatList(rotation.x, rotation.y, rotation.z, rotation.w));
        Vector3f scale = this.entityData.get(MODEL_SCALE);
        tag.put("ModelScale", newFloatList(scale.x, scale.y, scale.z));
    }
}

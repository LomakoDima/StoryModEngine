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

public class ModelEntity extends Entity {

    private static final EntityDataAccessor<String> MODEL_NAME =
            SynchedEntityData.defineId(ModelEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Quaternionf> MODEL_ROTATION =
            SynchedEntityData.defineId(ModelEntity.class, EntityDataSerializers.QUATERNION);
    private static final EntityDataAccessor<Vector3f> MODEL_SCALE =
            SynchedEntityData.defineId(ModelEntity.class, EntityDataSerializers.VECTOR3);

    public static final float MIN_SCALE = 0.01f;
    public static final float MAX_SCALE = 100f;

    private ModelBounds footprint = ModelBounds.EMPTY;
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

    public Quaternionf modelRotation() {
        return new Quaternionf(this.entityData.get(MODEL_ROTATION));
    }

    public void setModelRotation(Quaternionfc rotation) {
        Quaternionf normalized = new Quaternionf(rotation);
        if (!Float.isFinite(normalized.x) || !Float.isFinite(normalized.y) || !Float.isFinite(normalized.z) || !Float.isFinite(normalized.w)
                || normalized.lengthSquared() < 1.0e-8f) {
            return;
        }
        this.entityData.set(MODEL_ROTATION, normalized.normalize());
        refreshBox();
    }

    public Vector3f modelScale() {
        return new Vector3f(this.entityData.get(MODEL_SCALE));
    }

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

    public static Quaternionf yawRotation(float yawDegrees) {
        return new Quaternionf().rotateY((float) Math.toRadians(-Mth.wrapDegrees(yawDegrees)));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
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

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        if (footprint == null || footprint.isEmpty()) {
            return super.getDimensions(pose);
        }
        AABB box = transformedBox(footprint, extent, this.entityData.get(MODEL_ROTATION), this.entityData.get(MODEL_SCALE), 0, 0, 0);
        return EntityDimensions.fixed((float) Math.max(box.getXsize(), box.getZsize()), (float) box.getYsize());
    }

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

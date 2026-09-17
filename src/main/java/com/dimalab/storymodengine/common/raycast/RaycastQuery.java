package com.dimalab.storymodengine.common.raycast;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

public final class RaycastQuery {

    private static final double DEFAULT_DEBUG_SPACING = 0.5;

    private final Level level;
    private final Entity fromEntity;
    private final Vec3 start;
    private Vec3 direction;
    private Double distance;
    private RaycastMode mode;

    private ClipContext.Block blockShape = ClipContext.Block.COLLIDER;
    private ClipContext.Fluid fluidMode = ClipContext.Fluid.NONE;

    private final Set<Entity> excluded = new HashSet<>();
    private Predicate<Entity> entityFilter;
    private Predicate<BlockState> blockFilter;

    private ParticleOptions debugParticle;
    private double debugSpacing = DEFAULT_DEBUG_SPACING;

    RaycastQuery(Level level, Vec3 start, Entity fromEntity) {
        this.level = level;
        this.start = start;
        this.fromEntity = fromEntity;
    }

    public RaycastQuery direction(Vec3 direction) {
        this.direction = direction.normalize();
        return this;
    }

    public RaycastQuery to(Vec3 end) {
        Vec3 delta = end.subtract(start);
        double length = delta.length();
        this.distance = length;
        this.direction = length < 1.0e-6 ? new Vec3(0, 0, 1) : delta.scale(1.0 / length);
        return this;
    }

    public RaycastQuery distance(double distance) {
        this.distance = distance;
        return this;
    }

    public RaycastQuery blocks() {
        this.mode = RaycastMode.BLOCKS;
        return this;
    }

    public RaycastQuery entities() {
        this.mode = RaycastMode.ENTITIES;
        return this;
    }

    public RaycastQuery any() {
        this.mode = RaycastMode.ANY;
        return this;
    }

    public RaycastQuery collision() {
        this.blockShape = ClipContext.Block.COLLIDER;
        return this;
    }

    public RaycastQuery outline() {
        this.blockShape = ClipContext.Block.OUTLINE;
        return this;
    }

    public RaycastQuery visual() {
        this.blockShape = ClipContext.Block.VISUAL;
        return this;
    }

    public RaycastQuery ignoreFluids() {
        this.fluidMode = ClipContext.Fluid.NONE;
        return this;
    }

    public RaycastQuery sourceFluids() {
        this.fluidMode = ClipContext.Fluid.SOURCE_ONLY;
        return this;
    }

    public RaycastQuery anyFluids() {
        this.fluidMode = ClipContext.Fluid.ANY;
        return this;
    }

    public RaycastQuery blockFilter(Predicate<BlockState> filter) {
        this.blockFilter = this.blockFilter == null ? filter : this.blockFilter.and(filter);
        return this;
    }

    public RaycastQuery exclude(Entity... entities) {
        for (Entity entity : entities) {
            excluded.add(entity);
        }
        return this;
    }

    public RaycastQuery filter(Predicate<Entity> filter) {
        this.entityFilter = this.entityFilter == null ? filter : this.entityFilter.and(filter);
        return this;
    }

    public RaycastQuery filter(Class<? extends Entity> type) {
        return filter(type::isInstance);
    }

    public RaycastQuery livingEntities() {
        return filter(net.minecraft.world.entity.LivingEntity.class);
    }

    public RaycastQuery debug() {
        return debug(ParticleTypes.END_ROD);
    }

    public RaycastQuery debug(ParticleOptions particle) {
        return debug(particle, DEFAULT_DEBUG_SPACING);
    }

    public RaycastQuery debug(ParticleOptions particle, double spacing) {
        this.debugParticle = particle;
        this.debugSpacing = spacing;
        return this;
    }

    public RaycastResult cast() {
        requireReady();
        Vec3 end = start.add(direction.scale(distance));
        RaycastResult result = switch (mode) {
            case BLOCKS -> castBlocks(end);
            case ENTITIES -> castEntities(end);
            case ANY -> castAny(end);
        };
        if (debugParticle != null) {
            RaycastDebug.visualize(level, start, result, debugParticle, debugSpacing);
        }
        return result;
    }

    public List<RaycastResult> all() {
        if (mode != RaycastMode.ENTITIES) {
            throw new UnsupportedOperationException(
                    "Raycast.all() is only supported for .entities() — vanilla exposes no equivalent "
                            + "multi-hit primitive for .blocks()/.any() without re-implementing voxel traversal");
        }
        requireReady();
        Vec3 end = start.add(direction.scale(distance));
        BlockHitResult blockClamp = clipBlocks(end);
        Vec3 searchEnd = blockClamp.getType() != HitResult.Type.MISS ? blockClamp.getLocation() : end;

        List<RaycastResult> hits = new ArrayList<>();
        for (Entity candidate : level.getEntities(fromEntity, searchBox(searchEnd), entityPredicate())) {
            AABB hitBox = candidate.getBoundingBox().inflate(candidate.getPickRadius());
            hitBox.clip(start, searchEnd).ifPresent(hitPos ->
                    hits.add(RaycastResult.entity(new EntityHitResult(candidate, hitPos), start)));
        }
        hits.sort(Comparator.comparingDouble(RaycastResult::distance));
        return hits;
    }

    private void requireReady() {
        if (mode == null) {
            throw new IllegalStateException("Raycast: call .blocks()/.entities()/.any() before .cast()");
        }
        if (direction == null || distance == null) {
            throw new IllegalStateException("Raycast: call .distance(...) (with an entity/direction source) or .to(...) before .cast()");
        }
    }

    private RaycastResult castBlocks(Vec3 end) {
        BlockHitResult hit = clipBlocks(end);
        if (hit.getType() != HitResult.Type.MISS && passesBlockFilter(hit)) {
            return RaycastResult.block(hit, level, start);
        }
        return RaycastResult.miss(end, start, hit);
    }

    private RaycastResult castEntities(Vec3 end) {
        BlockHitResult blockClamp = clipBlocks(end);
        Vec3 searchEnd = blockClamp.getType() != HitResult.Type.MISS ? blockClamp.getLocation() : end;
        EntityHitResult entityHit = findNearestEntity(searchEnd);
        if (entityHit != null) {
            return RaycastResult.entity(entityHit, start);
        }
        return RaycastResult.miss(end, start, blockClamp);
    }

    private RaycastResult castAny(Vec3 end) {
        BlockHitResult blockHit = clipBlocks(end);
        Vec3 searchEnd = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : end;
        EntityHitResult entityHit = findNearestEntity(searchEnd);
        if (entityHit != null) {
            return RaycastResult.entity(entityHit, start);
        }
        if (blockHit.getType() != HitResult.Type.MISS && passesBlockFilter(blockHit)) {
            return RaycastResult.block(blockHit, level, start);
        }
        return RaycastResult.miss(end, start, blockHit);
    }

    private boolean passesBlockFilter(BlockHitResult hit) {
        return blockFilter == null || blockFilter.test(level.getBlockState(hit.getBlockPos()));
    }

    private BlockHitResult clipBlocks(Vec3 end) {
        return level.clip(new ClipContext(start, end, blockShape, fluidMode, fromEntity));
    }

    private EntityHitResult findNearestEntity(Vec3 searchEnd) {
        return ProjectileUtil.getEntityHitResult(level, fromEntity, start, searchEnd, searchBox(searchEnd), entityPredicate(), 0.0F);
    }

    private AABB searchBox(Vec3 searchEnd) {
        return fromEntity != null
                ? fromEntity.getBoundingBox().expandTowards(searchEnd.subtract(start)).inflate(1.0)
                : new AABB(start, searchEnd).inflate(1.0);
    }

    private Predicate<Entity> entityPredicate() {
        Predicate<Entity> base = EntitySelector.NO_SPECTATORS.and(Entity::isPickable);
        Predicate<Entity> withExclusions = excluded.isEmpty() ? base : base.and(e -> !excluded.contains(e));
        return entityFilter == null ? withExclusions : withExclusions.and(entityFilter);
    }
}

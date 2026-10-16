package com.dimalab.storymodengine.common.actor;

import com.dimalab.storymodengine.client.actor.ActorClientEffects;
import com.dimalab.storymodengine.common.scripting.registry.ZoneRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class SmeActorEntity extends Entity {

    private static final EntityDataAccessor<Integer> KIND =
            SynchedEntityData.defineId(SmeActorEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> NAME =
            SynchedEntityData.defineId(SmeActorEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<CompoundTag> PROPS =
            SynchedEntityData.defineId(SmeActorEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Integer> PULSE =
            SynchedEntityData.defineId(SmeActorEntity.class, EntityDataSerializers.INT);

    private static final float MARKER_HALF = 0.25f;

    private BlockPos lightPos;
    private int lightLevel;
    private String indexSignature = "";
    private final Set<UUID> inside = new HashSet<>();
    private final Set<UUID> fired = new HashSet<>();
    private final Map<UUID, Long> lastFired = new HashMap<>();

    public SmeActorEntity(EntityType<? extends SmeActorEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(KIND, 0);
        this.entityData.define(NAME, "");
        this.entityData.define(PROPS, ActorKind.values()[0].defaults());
        this.entityData.define(PULSE, 0);
    }

    public ActorKind kind() {
        int ordinal = this.entityData.get(KIND);
        ActorKind[] kinds = ActorKind.values();
        return ordinal >= 0 && ordinal < kinds.length ? kinds[ordinal] : ActorKind.LIGHT;
    }

    public void setKind(ActorKind kind) {
        this.entityData.set(KIND, kind.ordinal());
        setProps(kind.defaults());
    }

    public int pulseCount() {
        return this.entityData.get(PULSE);
    }

    public void pulse() {
        this.entityData.set(PULSE, this.entityData.get(PULSE) + 1);
    }

    public String actorName() {
        return this.entityData.get(NAME);
    }

    public void setActorName(String name) {
        this.entityData.set(NAME, name);
    }

    public CompoundTag props() {
        return this.entityData.get(PROPS).copy();
    }

    public void setProps(CompoundTag props) {
        this.entityData.set(PROPS, kind().sanitize(props));
        refreshBox();
    }

    public double propDouble(String key) {
        return this.entityData.get(PROPS).getDouble(key);
    }

    public int propInt(String key) {
        return this.entityData.get(PROPS).getInt(key);
    }

    public boolean propBool(String key) {
        return this.entityData.get(PROPS).getBoolean(key);
    }

    public boolean propBoolOr(String key, boolean fallback) {
        CompoundTag props = this.entityData.get(PROPS);
        return props.contains(key) ? props.getBoolean(key) : fallback;
    }

    public String propString(String key) {
        return this.entityData.get(PROPS).getString(key);
    }

    public ZoneRegistry.Zone zone() {
        return ActorIndex.zoneOf(kind(), position(), this.entityData.get(PROPS));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (PROPS.equals(key) || KIND.equals(key)) {
            refreshBox();
        }
    }

    private void refreshBox() {
        setBoundingBox(makeBoundingBox());
    }

    @Override
    protected AABB makeBoundingBox() {
        ZoneRegistry.Zone zone = kind().hasShape() ? zone() : null;
        if (zone != null) {
            if (zone.box() != null) {
                return zone.box();
            }
            double r = zone.radius();
            return new AABB(getX() - r, getY() - r, getZ() - r, getX() + r, getY() + r, getZ() + r);
        }
        return new AABB(getX() - MARKER_HALF, getY(), getZ() - MARKER_HALF, getX() + MARKER_HALF, getY() + MARKER_HALF * 2, getZ() + MARKER_HALF);
    }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        if (level().isClientSide) {
            ActorClientEffects.tick(this);
            return;
        }
        ServerLevel server = (ServerLevel) level();
        if (tickCount % 10 == 0) {
            syncIndex(server);
        }
        switch (kind()) {
            case LIGHT -> {
                if (tickCount % 10 == 0) updateLight(server);
            }
            case TRIGGER -> {
                if (tickCount % 4 == 0) checkTrigger(server);
            }
            default -> {
            }
        }
    }

    private void syncIndex(ServerLevel server) {
        if (!kind().isNamedPoint()) {
            return;
        }
        ActorIndex index = ActorIndex.get(server.getServer());
        String name = actorName();
        if (name.isEmpty() || index.nameTaken(name, getUUID())) {
            name = index.uniqueName(name.isEmpty() ? kind().id() : name, getUUID());
            setActorName(name);
        }
        String signature = name + "|" + kind() + "|" + position() + "|" + getYRot() + "|" + getXRot() + "|" + this.entityData.get(PROPS);
        if (signature.equals(indexSignature)) {
            return;
        }
        indexSignature = signature;
        index.put(name, new ActorIndex.Entry(getUUID(), kind(), server.dimension().location().toString(),
                position(), getYRot(), getXRot(), props()));
    }

    private void updateLight(ServerLevel server) {
        BlockPos target = blockPosition();
        int level = propInt("level");
        if (target.equals(lightPos) && level == lightLevel && isOurLight(server, target)) {
            return;
        }
        clearLight(server);
        BlockState current = server.getBlockState(target);
        if (current.isAir() || current.is(Blocks.LIGHT)) {
            server.setBlock(target, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, level), 3);
            lightPos = target;
            lightLevel = level;
        }
    }

    private boolean isOurLight(ServerLevel server, BlockPos pos) {
        BlockState state = server.getBlockState(pos);
        return state.is(Blocks.LIGHT) && state.getValue(LightBlock.LEVEL) == lightLevel;
    }

    private void clearLight(ServerLevel server) {
        if (lightPos != null && server.getBlockState(lightPos).is(Blocks.LIGHT)) {
            server.setBlock(lightPos, Blocks.AIR.defaultBlockState(), 3);
        }
        lightPos = null;
    }

    private void checkTrigger(ServerLevel server) {
        ZoneRegistry.Zone zone = zone();
        if (zone == null) {
            return;
        }
        long now = server.getGameTime();
        Set<UUID> present = new HashSet<>();
        for (ServerPlayer player : server.players()) {
            if (player.isSpectator() || !zone.contains(player.position())) {
                continue;
            }
            UUID id = player.getUUID();
            present.add(id);
            if (inside.contains(id)) {
                continue;
            }
            if (propBool("once") && fired.contains(id)) {
                continue;
            }
            long cooldownTicks = (long) (propDouble("cooldown") * 20.0);
            Long last = lastFired.get(id);
            if (last != null && now - last < cooldownTicks) {
                continue;
            }
            if (ActorScripts.run(getUUID(), actorName(), propString("action"), player)) {
                fired.add(id);
                lastFired.put(id, now);
            }
        }
        inside.clear();
        inside.addAll(present);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && reason.shouldDestroy()) {
            ServerLevel server = (ServerLevel) level();
            clearLight(server);
            ActorIndex.get(server.getServer()).remove(getUUID());
            ActorScripts.forget(getUUID());
        }
        super.remove(reason);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 256.0 * 256.0;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        ActorKind kind = ActorKind.byId(tag.getString("Kind"));
        if (kind != null) {
            this.entityData.set(KIND, kind.ordinal());
        }
        setActorName(tag.getString("Name"));
        setProps(tag.getCompound("Props"));
        if (tag.contains("LightPos")) {
            lightPos = NbtUtils.readBlockPos(tag.getCompound("LightPos"));
            lightLevel = tag.getInt("LightLevel");
        }
        fired.clear();
        ListTag list = tag.getList("Fired", Tag.TAG_INT_ARRAY);
        for (int i = 0; i < list.size(); i++) {
            fired.add(NbtUtils.loadUUID(list.get(i)));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("Kind", kind().id());
        tag.putString("Name", actorName());
        tag.put("Props", props());
        if (lightPos != null) {
            tag.put("LightPos", NbtUtils.writeBlockPos(lightPos));
            tag.putInt("LightLevel", lightLevel);
        }
        ListTag list = new ListTag();
        for (UUID id : fired) {
            list.add(NbtUtils.createUUID(id));
        }
        tag.put("Fired", list);
    }
}

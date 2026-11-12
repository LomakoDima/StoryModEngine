package com.dimalab.storymodengine.common.entity.npc;

import com.dimalab.storymodengine.api.entity.NpcAnimationMode;
import com.dimalab.storymodengine.api.entity.NpcBehavior;
import com.dimalab.storymodengine.api.entity.NpcHitboxMode;
import com.dimalab.storymodengine.common.entity.ai.NpcCollectItemsGoal;
import com.dimalab.storymodengine.common.entity.ai.NpcDestroyBlockGoal;
import com.dimalab.storymodengine.common.entity.ai.NpcPlaceBlockGoal;
import com.dimalab.storymodengine.common.entity.ai.NpcFollowGoal;
import com.dimalab.storymodengine.common.entity.ai.NpcMeleeAttackGoal;
import com.dimalab.storymodengine.common.entity.ai.NpcRandomStrollGoal;
import com.dimalab.storymodengine.common.entity.ai.NpcPatrolGoal;
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplate;
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplateApplier;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import java.util.LinkedHashSet;
import java.util.Set;
import com.dimalab.storymodengine.common.entity.ai.SmoothGroundNavigation;
import com.dimalab.storymodengine.common.entity.ai.SmoothLookControl;
import com.dimalab.storymodengine.common.entity.ai.SmoothMoveControl;
import com.dimalab.storymodengine.common.flow.FlowManager;
import com.dimalab.storymodengine.common.model.physics.ModelBounds;
import com.dimalab.storymodengine.common.model.physics.ModelPhysics;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import com.dimalab.storymodengine.common.entity.ai.NpcLookAtGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.SimpleContainer;
import com.dimalab.storymodengine.common.container.ContainerNbt;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class NpcEntity extends PathfinderMob {

    private static final EntityDataAccessor<String> MODEL =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> BEHAVIOR =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HITBOX_MODE =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> ANIMATION =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> BODY_WIDTH =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<String> SKIN_OWNER =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> SCRIPT_NAME =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> ANIMATION_MODE =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> HAS_TARGET =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> IS_BREAKING_BLOCK =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> TEMPLATE =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> SCALE =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<String> OVERRIDES =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<java.util.Optional<BlockPos>> HOME =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);

    private static final float DOORWAY_SAFE_HEIGHT = 1.99F;
    private static final float MAX_HEIGHT = 4.0F;
    public static final float DEFAULT_BODY_WIDTH = 0.6F;
    public static final float AUTO_BODY_WIDTH = -1F;
    private static final float MIN_BODY_WIDTH = 0.1F;

    private static final float LOOK_RANGE = 16.0F;

    private EntityDimensions dimensions = EntityDimensions.scalable(DEFAULT_BODY_WIDTH, 1.95F);

    public NpcEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.moveControl = new SmoothMoveControl(this);
        this.lookControl = new SmoothLookControl(this);
        setPersistenceRequired();
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        SmoothGroundNavigation navigation = new SmoothGroundNavigation(this, level);
        navigation.setCanOpenDoors(true);
        return navigation;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        updateSwingTime();
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        checkDespawn();
        NpcEvents.tickNear(this, playersNear);
    }

    private final java.util.Set<java.util.UUID> playersNear = new java.util.HashSet<>();

    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && isAlive()) {
            NpcEvents.onHit(this, source);
        }
        return hurt;
    }

    @Override
    public void die(net.minecraft.world.damagesource.DamageSource source) {
        if (!level().isClientSide) {
            NpcEvents.onDeath(this, source);
        }
        super.die(source);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(MODEL, "");
        this.entityData.define(BEHAVIOR, NpcBehavior.PASSIVE.ordinal());
        this.entityData.define(HITBOX_MODE, NpcHitboxMode.PUSHABLE.ordinal());
        this.entityData.define(ANIMATION, "");
        this.entityData.define(BODY_WIDTH, AUTO_BODY_WIDTH);
        this.entityData.define(SKIN_OWNER, "");
        this.entityData.define(SCRIPT_NAME, "");
        this.entityData.define(ANIMATION_MODE, NpcAnimationMode.LOOP.ordinal());
        this.entityData.define(HAS_TARGET, false);
        this.entityData.define(IS_BREAKING_BLOCK, false);
        this.entityData.define(TEMPLATE, "");
        this.entityData.define(SCALE, 1F);
        this.entityData.define(OVERRIDES, "");
        this.entityData.define(HOME, java.util.Optional.empty());
    }

    private String overridesRaw = "";
    private JsonObject overridesCache = new JsonObject();
    @Nullable
    private NpcTemplate.Behavior behaviorConfig;
    @Nullable
    private NpcTemplate effectiveTemplate;
    private String appliedEquipment = "";
    private Set<String> appliedAttributes = new LinkedHashSet<>();

    @Nullable
    public ResourceLocation templateId() {
        String raw = this.entityData.get(TEMPLATE);
        return raw.isEmpty() ? null : ResourceLocation.tryParse(raw);
    }

    public void setTemplateId(@Nullable ResourceLocation id) {
        this.entityData.set(TEMPLATE, id == null ? "" : id.toString());
    }

    public JsonObject overrides() {
        String raw = this.entityData.get(OVERRIDES);
        if (!raw.equals(overridesRaw)) {
            overridesRaw = raw;
            overridesCache = parseOverrides(raw);
        }
        return overridesCache;
    }

    public void setOverrides(@Nullable JsonObject overrides) {
        this.entityData.set(OVERRIDES, overrides == null || overrides.size() == 0 ? "" : overrides.toString());
    }

    private static JsonObject parseOverrides(String raw) {
        if (raw.isEmpty()) {
            return new JsonObject();
        }
        try {
            return JsonParser.parseString(raw).getAsJsonObject();
        } catch (Exception e) {
            return new JsonObject();
        }
    }

    public float npcScale() {
        return this.entityData.get(SCALE);
    }

    public void setNpcScale(float scale) {
        this.entityData.set(SCALE, Float.isFinite(scale) ? Math.max(0.1F, Math.min(scale, 8F)) : 1F);
    }

    public boolean hasHome() {
        return this.entityData.get(HOME).isPresent();
    }

    public BlockPos home() {
        return this.entityData.get(HOME).orElse(blockPosition());
    }

    public void setHome(@Nullable BlockPos home) {
        this.entityData.set(HOME, java.util.Optional.ofNullable(home));
    }

    @Nullable
    public NpcTemplate effectiveTemplate() {
        return effectiveTemplate;
    }

    public void setEffectiveTemplate(@Nullable NpcTemplate template) {
        this.effectiveTemplate = template;
    }

    @Nullable
    public NpcTemplate.Behavior behaviorConfig() {
        return behaviorConfig;
    }

    public void setBehaviorConfig(NpcBehavior mode, @Nullable NpcTemplate.Behavior config) {
        this.behaviorConfig = config;
        if (behavior() != mode) {
            setBehavior(mode);
        } else {
            applyBehavior();
        }
    }

    public String appliedEquipment() {
        return appliedEquipment;
    }

    public void setAppliedEquipment(String json) {
        this.appliedEquipment = json == null ? "" : json;
    }

    public Set<String> appliedAttributes() {
        return Set.copyOf(appliedAttributes);
    }

    public void setAppliedAttributes(Set<String> ids) {
        this.appliedAttributes = new LinkedHashSet<>(ids);
    }

    public boolean hasTarget() {
        return this.entityData.get(HAS_TARGET);
    }

    public boolean isBreakingBlock() {
        return this.entityData.get(IS_BREAKING_BLOCK);
    }

    public void setBreakingBlockAnim(boolean breaking) {
        this.entityData.set(IS_BREAKING_BLOCK, breaking);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        boolean hadTarget = getTarget() != null;
        super.setTarget(target);
        this.entityData.set(HAS_TARGET, target != null);
        if (combatWeaponItemId != null) {
            if (target != null && !hadTarget) {
                preTargetMainHand = getMainHandItem().copy();
                Item weapon = ForgeRegistries.ITEMS.getValue(parseItemId(combatWeaponItemId));
                if (weapon != null) {
                    setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon));
                }
            } else if (target == null && hadTarget && restorePreviousWeapon && preTargetMainHand != null) {
                setItemSlot(EquipmentSlot.MAINHAND, preTargetMainHand);
                preTargetMainHand = null;
            }
        }
    }

    @Nullable
    private String combatWeaponItemId;
    private boolean restorePreviousWeapon = true;
    @Nullable
    private ItemStack preTargetMainHand;

    public void setCombatWeapon(@Nullable String itemId, boolean restorePrevious) {
        this.combatWeaponItemId = (itemId == null || itemId.isEmpty()) ? null : itemId;
        this.restorePreviousWeapon = restorePrevious;
    }

    public void clearCombatWeapon() {
        this.combatWeaponItemId = null;
    }

    public String modelName() {
        return this.entityData.get(MODEL);
    }

    public void setModelName(String name) {
        this.entityData.set(MODEL, name);
    }

    public NpcBehavior behavior() {
        return NpcBehavior.byOrdinal(this.entityData.get(BEHAVIOR));
    }

    public void setBehavior(NpcBehavior behavior) {
        this.entityData.set(BEHAVIOR, behavior.ordinal());
    }

    public NpcHitboxMode hitboxMode() {
        return NpcHitboxMode.byOrdinal(this.entityData.get(HITBOX_MODE));
    }

    public void setHitboxMode(NpcHitboxMode mode) {
        this.entityData.set(HITBOX_MODE, mode.ordinal());
    }

    public String animation() {
        return this.entityData.get(ANIMATION);
    }

    public void setAnimation(String animation) {
        this.entityData.set(ANIMATION, animation == null ? "" : animation);
    }

    public NpcAnimationMode animationMode() {
        return NpcAnimationMode.byOrdinal(this.entityData.get(ANIMATION_MODE));
    }

    public void setAnimationMode(NpcAnimationMode mode) {
        this.entityData.set(ANIMATION_MODE, mode.ordinal());
    }

    public void setBodyWidth(float width) {
        this.entityData.set(BODY_WIDTH, width);
    }

    public float bodyWidth() {
        return this.entityData.get(BODY_WIDTH);
    }

    public void resetBodyWidth() {
        this.entityData.set(BODY_WIDTH, AUTO_BODY_WIDTH);
    }

    public String skinOwner() {
        return this.entityData.get(SKIN_OWNER);
    }

    public void setSkinOwner(String nameOrUuid) {
        this.entityData.set(SKIN_OWNER, nameOrUuid == null ? "" : nameOrUuid);
    }

    public String scriptName() {
        return this.entityData.get(SCRIPT_NAME);
    }

    public void setScriptName(String name) {
        this.entityData.set(SCRIPT_NAME, name == null ? "" : name);
    }

    @Nullable
    private Vec3 lookOverridePos;
    @Nullable
    private UUID lookOverridePlayer;

    @Nullable
    public Vec3 lookOverridePos() {
        return lookOverridePos;
    }

    @Nullable
    public UUID lookOverridePlayer() {
        return lookOverridePlayer;
    }

    public void setLookOverridePos(Vec3 pos) {
        this.lookOverridePos = pos;
        this.lookOverridePlayer = null;
    }

    public void setLookOverridePlayer(UUID playerId) {
        this.lookOverridePlayer = playerId;
        this.lookOverridePos = null;
    }

    public void clearLookOverride() {
        this.lookOverridePos = null;
        this.lookOverridePlayer = null;
    }

    @Nullable
    private UUID followTarget;

    @Nullable
    public UUID followTarget() {
        return followTarget;
    }

    public void setFollowTarget(UUID playerId) {
        this.followTarget = playerId;
    }

    @Nullable
    private String collectFilter;
    @Nullable
    private Item collectItem;
    private double collectRadius = 8.0D;

    @Nullable
    public String collectFilter() {
        return collectFilter;
    }

    public void setCollectFilter(@Nullable String itemId) {
        this.collectFilter = itemId;
        this.collectItem = (itemId == null || itemId.isEmpty()) ? null : ForgeRegistries.ITEMS.getValue(parseItemId(itemId));
    }

    public double collectRadius() {
        return collectRadius;
    }

    public void setCollectRadius(double radius) {
        this.collectRadius = radius;
    }

    @Override
    public boolean wantsToPickUp(ItemStack stack) {
        if (inventory.getContainerSize() > 0 && !inventory.canAddItem(stack)) {
            return false;
        }
        if (collectFilter == null) {
            return inventory.getContainerSize() > 0 || super.wantsToPickUp(stack);
        }
        return collectFilter.isEmpty() || (collectItem != null && stack.is(collectItem));
    }

    private static ResourceLocation parseItemId(String raw) {
        return raw.contains(":") ? new ResourceLocation(raw) : new ResourceLocation("minecraft", raw);
    }

    private SimpleContainer inventory = new SimpleContainer(0);

    private final Map<String, int[]> tradeUses = new HashMap<>();

    public SimpleContainer inventory() {
        return inventory;
    }

    public void setInventorySize(int size) {
        int clamped = Math.max(0, Math.min(size, 54));
        if (clamped == inventory.getContainerSize()) {
            return;
        }
        SimpleContainer resized = new SimpleContainer(clamped);
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (i < clamped) {
                resized.setItem(i, stack);
            } else if (!level().isClientSide) {
                spawnAtLocation(stack);
            }
        }
        inventory = resized;
    }

    public int[] tradeUses(String tradeName) {
        int[] uses = tradeUses.get(tradeName);
        return uses == null ? new int[0] : uses.clone();
    }

    public void setTradeUses(String tradeName, int[] uses) {
        tradeUses.put(tradeName, uses.clone());
    }

    public void clearTradeUses() {
        tradeUses.clear();
    }

    @Override
    protected void pickUpItem(ItemEntity itemEntity) {
        if (inventory.getContainerSize() == 0) {
            super.pickUpItem(itemEntity);
            return;
        }
        ItemStack stack = itemEntity.getItem();
        int before = stack.getCount();
        ItemStack rest = inventory.addItem(stack.copy());
        int taken = before - rest.getCount();
        if (taken <= 0) {
            return;
        }
        onItemPickup(itemEntity);
        take(itemEntity, taken);
        stack.shrink(taken);
        if (stack.isEmpty()) {
            itemEntity.discard();
        }
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.removeItemNoUpdate(i);
            if (!stack.isEmpty()) {
                spawnAtLocation(stack);
            }
        }
    }

    private long movementGeneration = 0L;

    public long movementGeneration() {
        return movementGeneration;
    }

    private boolean scriptNavigationActive = false;

    public boolean isScriptNavigationActive() {
        return scriptNavigationActive && !getNavigation().isDone();
    }

    public void markScriptNavigationActive() {
        scriptNavigationActive = true;
    }

    public void noteExternalMovementTakeover() {
        movementGeneration++;
    }

    public void beginMovementChannel() {
        movementGeneration++;
        scriptNavigationActive = false;
        removeFollowGoal();
        removeCollectGoal();
        removeDestroyBlockGoal();
        removePlaceBlockGoal();
        getNavigation().stop();
    }

    @Nullable
    private BlockPos destroyBlockTarget;
    private boolean destroyBlockRequireTool = true;

    @Nullable
    public BlockPos destroyBlockTarget() {
        return destroyBlockTarget;
    }

    public void setDestroyBlockTarget(@Nullable BlockPos pos) {
        this.destroyBlockTarget = pos;
    }

    public boolean destroyBlockRequireTool() {
        return destroyBlockRequireTool;
    }

    public void setDestroyBlockRequireTool(boolean requireTool) {
        this.destroyBlockRequireTool = requireTool;
    }

    public void ensureDestroyBlockGoal() {
        boolean present = this.goalSelector.getAvailableGoals().stream()
                .anyMatch(g -> g.getGoal() instanceof NpcDestroyBlockGoal);
        if (!present) {
            this.goalSelector.addGoal(3, new NpcDestroyBlockGoal(this));
        }
    }

    public void removeDestroyBlockGoal() {
        this.goalSelector.getAvailableGoals().stream()
                .map(WrappedGoal::getGoal)
                .filter(g -> g instanceof NpcDestroyBlockGoal)
                .findFirst()
                .ifPresent(g -> this.goalSelector.removeGoal(g));
    }

    @Nullable
    private BlockPos placeBlockTarget;
    private Direction placeBlockFacing = Direction.UP;

    @Nullable
    public BlockPos placeBlockTarget() {
        return placeBlockTarget;
    }

    public void setPlaceBlockTarget(@Nullable BlockPos pos) {
        this.placeBlockTarget = pos;
    }

    public Direction placeBlockFacing() {
        return placeBlockFacing;
    }

    public void setPlaceBlockFacing(Direction facing) {
        this.placeBlockFacing = facing;
    }

    public void ensurePlaceBlockGoal() {
        boolean present = this.goalSelector.getAvailableGoals().stream()
                .anyMatch(g -> g.getGoal() instanceof NpcPlaceBlockGoal);
        if (!present) {
            this.goalSelector.addGoal(3, new NpcPlaceBlockGoal(this));
        }
    }

    public void removePlaceBlockGoal() {
        this.goalSelector.getAvailableGoals().stream()
                .map(WrappedGoal::getGoal)
                .filter(g -> g instanceof NpcPlaceBlockGoal)
                .findFirst()
                .ifPresent(g -> this.goalSelector.removeGoal(g));
    }

    public ServerPlayer fakePlayer() {
        ServerLevel level = (ServerLevel) level();
        ServerPlayer fake = FakePlayerFactory.get(level, new GameProfile(getUUID(), "npc"));
        fake.setPos(position());
        fake.setYRot(getYRot());
        fake.setXRot(getXRot());
        fake.setItemInHand(InteractionHand.MAIN_HAND, getMainHandItem().copy());
        return fake;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MODEL.equals(key) || BODY_WIDTH.equals(key) || SCALE.equals(key)) {
            refreshModelDimensions();
        } else if (BEHAVIOR.equals(key)) {
            applyBehavior();
        }
    }

    private void refreshModelDimensions() {
        String name = modelName();
        float explicitWidth = this.entityData.get(BODY_WIDTH);
        if (name.isEmpty()) {
            this.dimensions = EntityDimensions.scalable(explicitWidth > 0F ? explicitWidth : DEFAULT_BODY_WIDTH, 1.95F);
            refreshDimensions();
            return;
        }
        ModelBounds bounds = ModelPhysics.bounds(name);
        float height = bounds.isEmpty() ? 1.95F : bounds.sizeY();
        if (height > DOORWAY_SAFE_HEIGHT && height < 3.0F) {
            height = DOORWAY_SAFE_HEIGHT;
        }
        float width;
        if (explicitWidth > 0F) {
            width = explicitWidth;
        } else {
            ModelBounds footprint = ModelPhysics.footprint(name);
            width = footprint.isEmpty() ? DEFAULT_BODY_WIDTH
                    : Math.max(Math.max(footprint.sizeX(), footprint.sizeZ()), MIN_BODY_WIDTH);
        }
        this.dimensions = EntityDimensions.scalable(width, Math.min(height, MAX_HEIGHT));
        refreshDimensions();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        float scale = npcScale();
        return scale == 1F ? dimensions : dimensions.scale(scale);
    }

    @Override
    protected void registerGoals() {
        applyBehavior();
    }

    private void applyBehavior() {
        if (this.goalSelector == null || this.targetSelector == null || level().isClientSide) {
            return;
        }
        this.goalSelector.removeAllGoals(goal -> true);
        this.targetSelector.removeAllGoals(goal -> true);
        setTarget(null);

        NpcBehavior behavior = behavior();
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));

        if (behavior == NpcBehavior.HOSTILE) {
            this.goalSelector.addGoal(1, new NpcMeleeAttackGoal(this, 1.0D, false));
            this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
            this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        } else if (behavior == NpcBehavior.PASSIVE) {
            this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
            this.goalSelector.addGoal(1, new NpcMeleeAttackGoal(this, 1.0D, false));
        }

        NpcTemplate.Behavior config = behaviorConfig;
        if (config == null) {
            if (behavior != NpcBehavior.STATIONARY) {
                this.goalSelector.addGoal(5, new NpcRandomStrollGoal(this, 1.0D));
            }
            this.goalSelector.addGoal(6, new NpcLookAtGoal(this, LOOK_RANGE));
            this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
            return;
        }

        if (config.attackMonsters().enabled()) {
            double range = config.attackMonsters().range();
            this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Monster.class, 10, true, false,
                    target -> target.distanceToSqr(this) <= range * range));
            if (behavior == NpcBehavior.STATIONARY) {
                this.goalSelector.addGoal(1, new NpcMeleeAttackGoal(this, 1.0D, false));
            }
        }
        if (config.stayHome().enabled() && hasHome()) {
            restrictTo(home(), (int) Math.ceil(config.stayHome().radius()));
            this.goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 1.0D));
        } else if (config.wander().radius() > 0F && hasHome()) {
            restrictTo(home(), (int) Math.ceil(config.wander().radius()));
        } else {
            clearRestriction();
        }
        if (config.patrol().enabled() && !config.patrol().points().isEmpty()) {
            this.goalSelector.addGoal(4, new NpcPatrolGoal(this, config.patrol()));
        }
        if (config.wander().enabled() && behavior != NpcBehavior.STATIONARY) {
            this.goalSelector.addGoal(5, new NpcRandomStrollGoal(this, config.wander().speed()));
        }
        if (config.pickupLoot().enabled()) {
            setCollectFilter(config.pickupLoot().item().isBlank() ? "" : config.pickupLoot().item());
            setCollectRadius(config.pickupLoot().radius());
            setCanPickUpLoot(true);
            this.goalSelector.addGoal(3, new NpcCollectItemsGoal(this));
        }
        if (config.lookAtPlayer().enabled()) {
            this.goalSelector.addGoal(6, new NpcLookAtGoal(this, config.lookAtPlayer().range()));
            this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        }
    }

    public void ensureFollowGoal() {
        boolean present = this.goalSelector.getAvailableGoals().stream()
                .anyMatch(g -> g.getGoal() instanceof NpcFollowGoal);
        if (!present) {
            this.goalSelector.addGoal(2, new NpcFollowGoal(this));
        }
    }

    public void removeFollowGoal() {
        this.goalSelector.getAvailableGoals().stream()
                .map(WrappedGoal::getGoal)
                .filter(g -> g instanceof NpcFollowGoal)
                .findFirst()
                .ifPresent(g -> this.goalSelector.removeGoal(g));
    }

    public void ensureCollectGoal() {
        boolean present = this.goalSelector.getAvailableGoals().stream()
                .anyMatch(g -> g.getGoal() instanceof NpcCollectItemsGoal);
        if (!present) {
            this.goalSelector.addGoal(3, new NpcCollectItemsGoal(this));
        }
    }

    public void removeCollectGoal() {
        this.goalSelector.getAvailableGoals().stream()
                .map(WrappedGoal::getGoal)
                .filter(g -> g instanceof NpcCollectItemsGoal)
                .findFirst()
                .ifPresent(g -> this.goalSelector.removeGoal(g));
    }

    public void ensureAttackGoal() {
        boolean present = this.goalSelector.getAvailableGoals().stream()
                .anyMatch(g -> g.getGoal() instanceof MeleeAttackGoal);
        if (!present) {
            this.goalSelector.addGoal(1, new NpcMeleeAttackGoal(this, 1.0D, false));
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!level().isClientSide && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer && !scriptName().isEmpty()) {
            NpcDefinition definition = NpcDefinitionRegistry.get(scriptName());
            if (definition != null) {
                var scriptContext = com.dimalab.storymodengine.common.scripting.api.SmeContext.of(com.dimalab.storymodengine.common.scripting.api.SmeContext.SELF, this);
                if (player.isShiftKeyDown() && definition.onShiftInteractFlowId() != null) {
                    FlowManager.start(definition.onShiftInteractFlowId(), serverPlayer, scriptContext);
                    return InteractionResult.sidedSuccess(false);
                }
                if (definition.onInteractFlowId() != null) {
                    FlowManager.start(definition.onInteractFlowId(), serverPlayer, scriptContext);
                    return InteractionResult.sidedSuccess(false);
                }
            }
        }
        if (!level().isClientSide && player instanceof ServerPlayer serverPlayer && effectiveTemplate != null
                && NpcTemplateApplier.interact(this, serverPlayer, player.isShiftKeyDown())) {
            return InteractionResult.sidedSuccess(false);
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public boolean canBeCollidedWith() {
        return hitboxMode() == NpcHitboxMode.SOLID && isAlive();
    }

    @Override
    public boolean isPushable() {
        return hitboxMode() == NpcHitboxMode.PUSHABLE;
    }

    @Override
    public void push(Entity entity) {
        if (hitboxMode() != NpcHitboxMode.GHOST) {
            super.push(entity);
        }
    }

    @Override
    public boolean isPickable() {
        return hitboxMode() != NpcHitboxMode.GHOST && !isRemoved();
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    public int getMaxHeadXRot() {
        return 40;
    }

    @Override
    public int getMaxHeadYRot() {
        return 80;
    }

    @Override
    public int getHeadRotSpeed() {
        return 10;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Model", modelName());
        tag.putString("Behavior", behavior().name());
        tag.putString("HitboxMode", hitboxMode().name());
        tag.putString("Animation", animation());
        tag.putFloat("BodyWidth", this.entityData.get(BODY_WIDTH));
        tag.putString("SkinOwner", skinOwner());
        tag.putInt("InventorySize", inventory.getContainerSize());
        tag.put("Inventory", ContainerNbt.save(inventory));
        CompoundTag uses = new CompoundTag();
        tradeUses.forEach(uses::putIntArray);
        tag.put("TradeUses", uses);
        tag.putString("ScriptName", scriptName());
        tag.putString("Template", this.entityData.get(TEMPLATE));
        if (!this.entityData.get(OVERRIDES).isEmpty()) {
            tag.putString("Overrides", this.entityData.get(OVERRIDES));
        }
        if (hasHome()) {
            tag.putLong("Home", home().asLong());
        }
        tag.putFloat("Scale", npcScale());
        tag.putString("AppliedEquipment", appliedEquipment);
        ListTag attributes = new ListTag();
        for (String id : appliedAttributes) {
            attributes.add(StringTag.valueOf(id));
        }
        tag.put("AppliedAttributes", attributes);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("BodyWidth")) {
            setBodyWidth(tag.getFloat("BodyWidth"));
        }
        if (tag.contains("Model")) {
            setModelName(tag.getString("Model"));
        }
        if (tag.contains("Behavior")) {
            setBehavior(parseOr(NpcBehavior.class, tag.getString("Behavior"), NpcBehavior.PASSIVE));
        }
        if (tag.contains("HitboxMode")) {
            setHitboxMode(parseOr(NpcHitboxMode.class, tag.getString("HitboxMode"), NpcHitboxMode.PUSHABLE));
        }
        if (tag.contains("Animation")) {
            setAnimation(tag.getString("Animation"));
        }
        if (tag.contains("SkinOwner")) {
            setSkinOwner(tag.getString("SkinOwner"));
        }
        if (tag.contains("InventorySize")) {
            inventory = new SimpleContainer(Math.max(0, Math.min(tag.getInt("InventorySize"), 54)));
            ContainerNbt.load(inventory, ContainerNbt.list(tag, "Inventory"), stack -> { });
        }
        tradeUses.clear();
        CompoundTag uses = tag.getCompound("TradeUses");
        for (String trade : uses.getAllKeys()) {
            tradeUses.put(trade, uses.getIntArray(trade));
        }
        if (tag.contains("ScriptName") && scriptName().isEmpty()) {
            setScriptName(tag.getString("ScriptName"));
        }
        if (tag.contains("Scale")) {
            setNpcScale(tag.getFloat("Scale"));
        }
        if (tag.contains("Home")) {
            setHome(BlockPos.of(tag.getLong("Home")));
        }
        setOverrides(parseOverrides(tag.getString("Overrides")));
        appliedEquipment = tag.getString("AppliedEquipment");
        appliedAttributes = new LinkedHashSet<>();
        for (Tag entry : tag.getList("AppliedAttributes", Tag.TAG_STRING)) {
            appliedAttributes.add(entry.getAsString());
        }
        if (tag.contains("Template")) {
            this.entityData.set(TEMPLATE, tag.getString("Template"));
        }
        if (!level().isClientSide && templateId() != null) {
            NpcTemplateApplier.apply(this, false);
        }
    }

    private static <E extends Enum<E>> E parseOr(Class<E> type, String name, E fallback) {
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.FOLLOW_RANGE, 35.0D)
                .add(Attributes.ATTACK_DAMAGE, 2.0D)
                .add(Attributes.ATTACK_KNOCKBACK, 0.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.0D);
    }
}

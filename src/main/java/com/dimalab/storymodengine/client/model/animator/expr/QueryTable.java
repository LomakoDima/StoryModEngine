package com.dimalab.storymodengine.client.model.animator.expr;

import com.dimalab.storymodengine.client.model.locomotion.LocomotionState;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import java.util.HashMap;
import java.util.Map;

public final class QueryTable {

    public static final Map<String, QueryAccessor> ENTRIES = build();

    private QueryTable() {
    }

    @FunctionalInterface
    private interface EntityFloat {
        float apply(Entity entity);
    }

    @FunctionalInterface
    private interface LivingFloat {
        float apply(LivingEntity entity);
    }

    @FunctionalInterface
    private interface LivingContextFloat {
        float apply(LivingEntity entity, AnimEvalContext context);
    }

    @FunctionalInterface
    private interface MobFloat {
        float apply(Mob mob);
    }

    @FunctionalInterface
    private interface LocomotionFloat {
        float apply(LocomotionState state);
    }

    private static Map<String, QueryAccessor> build() {
        Map<String, QueryAccessor> t = new HashMap<>();

        context(t, "partial_tick", c -> c.partialTick);
        context(t, "game_time", c -> c.gameTime);
        context(t, "life_time", c -> c.time);
        context(t, "age", c -> c.time);
        context(t, "anim_time", c -> c.time);
        context(t, "layer_time", c -> c.layerTime);
        context(t, "layer_age", c -> c.layerAge);
        context(t, "layer_weight", c -> c.layerWeight);
        context(t, "state_time", c -> c.stateTime);
        context(t, "horizontal_speed", c -> c.horizontalSpeed);
        context(t, "limb_swing_amount", c -> Math.min(1f, c.limbSwingAmount));
        context(t, "limb_phase", c -> {
            float cycles = c.limbSwing * 0.6662f / (float) (Math.PI * 2.0);
            return cycles - (float) Math.floor(cycles);
        });
        context(t, "local_forward_speed", c -> c.localForwardSpeed);
        context(t, "local_side_speed", c -> c.localSideSpeed);
        context(t, "signed_horizontal_speed", c -> c.signedHorizontalSpeed);
        context(t, "movement_animation_speed", c -> c.signedHorizontalSpeed);
        context(t, "ground_speed", c -> c.signedHorizontalSpeed);
        context(t, "head_y_rotation", c -> c.headYaw);
        context(t, "head_x_rotation", c -> c.headPitch);
        context(t, "body_y_rotation", c -> c.bodyYaw);
        context(t, "head_body_y_delta", c -> c.headBodyYawDelta);

        entity(t, "entity_id", e -> (float) e.getId());
        entity(t, "is_alive", e -> bool(e.isAlive()));
        entity(t, "is_on_ground", e -> bool(e.onGround()));
        entity(t, "velocity_x", e -> (float) e.getDeltaMovement().x);
        entity(t, "velocity_y", e -> (float) e.getDeltaMovement().y);
        entity(t, "velocity_z", e -> (float) e.getDeltaMovement().z);
        entity(t, "fall_distance", e -> e.fallDistance);
        entity(t, "is_in_water", e -> bool(e.isInWater()));
        entity(t, "is_under_water", e -> bool(e.isUnderWater()));
        entity(t, "is_in_lava", e -> bool(e.isInLava()));
        entity(t, "is_on_fire", e -> bool(e.isOnFire()));
        entity(t, "remaining_fire_ticks", e -> (float) e.getRemainingFireTicks());
        entity(t, "is_crouching", e -> bool(e.isCrouching()));
        entity(t, "is_sprinting", e -> bool(e.isSprinting()));
        entity(t, "is_swimming", e -> bool(e.isSwimming()));
        entity(t, "is_invisible", e -> bool(e.isInvisible()));
        entity(t, "is_passenger", e -> bool(e.isPassenger()));
        entity(t, "is_vehicle", e -> bool(e.isVehicle()));
        entity(t, "is_no_gravity", e -> bool(e.isNoGravity()));
        entity(t, "is_in_wall", e -> bool(e.isInWall()));
        entity(t, "is_shift_key_down", e -> bool(e.isShiftKeyDown()));
        entity(t, "is_sneaking", e -> bool(e.isShiftKeyDown()));
        entity(t, "is_visually_swimming", e -> bool(e.isVisuallySwimming()));
        entity(t, "is_visually_crawling", e -> bool(e.isVisuallyCrawling()));
        entity(t, "is_glowing", e -> bool(e.isCurrentlyGlowing()));
        entity(t, "eye_height", Entity::getEyeHeight);
        entity(t, "bbox_width", Entity::getBbWidth);
        entity(t, "bbox_height", Entity::getBbHeight);
        entity(t, "horizontal_collision", e -> bool(e.horizontalCollision));
        entity(t, "vertical_collision", e -> bool(e.verticalCollision));
        entity(t, "vertical_collision_below", e -> bool(e.verticalCollisionBelow));
        entity(t, "invulnerable_time", e -> (float) e.invulnerableTime);
        entity(t, "has_custom_name", e -> bool(e.hasCustomName()));
        entity(t, "move_dist", e -> e.walkDist);
        entity(t, "fly_dist", e -> e.flyDist);
        entity(t, "is_spectator", e -> bool(e.isSpectator()));
        entity(t, "is_silent", e -> bool(e.isSilent()));
        entity(t, "is_freezing", e -> bool(e.isFreezing()));
        entity(t, "is_invulnerable", e -> bool(e.isInvulnerable()));
        entity(t, "is_attackable", e -> bool(e.isAttackable()));
        entity(t, "is_effective_ai", e -> bool(e.isEffectiveAi()));
        entity(t, "eye_y", e -> (float) e.getEyeY());
        entity(t, "max_fall_distance", e -> (float) e.getMaxFallDistance());
        entity(t, "is_custom_name_visible", e -> bool(e.isCustomNameVisible()));

        living(t, "hurt_time", e -> (float) e.hurtTime);
        living(t, "hurt_duration", e -> (float) e.hurtDuration);
        living(t, "health", LivingEntity::getHealth);
        living(t, "max_health", LivingEntity::getMaxHealth);
        living(t, "health_ratio", e -> e.getHealth() / Math.max(1f, e.getMaxHealth()));
        living(t, "is_dead_or_dying", e -> bool(e.isDeadOrDying()));
        living(t, "death_time", e -> (float) e.deathTime);
        living(t, "death_progress", e -> (float) e.deathTime / LivingEntity.DEATH_DURATION);
        living(t, "armor_value", e -> (float) e.getArmorValue());
        living(t, "absorption_amount", LivingEntity::getAbsorptionAmount);
        living(t, "is_using_item", e -> bool(e.isUsingItem()));
        living(t, "use_item_remaining_ticks", e -> (float) e.getUseItemRemainingTicks());
        living(t, "ticks_using_item", e -> (float) e.getTicksUsingItem());
        living(t, "is_blocking", e -> bool(e.isBlocking()));
        living(t, "swing_time", e -> e.attackAnim);
        living(t, "is_swinging", e -> bool(e.attackAnim > 0f));
        living(t, "is_fall_flying", e -> bool(e.isFallFlying()));
        living(t, "is_climbing", e -> bool(e.onClimbable()));
        living(t, "is_sleeping", e -> bool(e.isSleeping()));
        living(t, "ticks_frozen", e -> (float) e.getTicksFrozen());
        living(t, "percent_frozen", LivingEntity::getPercentFrozen);
        living(t, "is_fully_frozen", e -> bool(e.isFullyFrozen()));
        living(t, "walk_animation_speed", e -> e.walkAnimation.speed());
        living(t, "walk_animation_position", e -> e.walkAnimation.position());
        living(t, "is_moving", e -> bool(Math.abs(e.getDeltaMovement().horizontalDistance()) > 1.0e-4));
        living(t, "air_supply", e -> (float) e.getAirSupply());
        living(t, "max_air_supply", e -> (float) e.getMaxAirSupply());
        living(t, "is_autospin_attack", e -> bool(e.isAutoSpinAttack()));
        living(t, "speed", LivingEntity::getSpeed);
        living(t, "is_sensitive_to_water", e -> bool(e.isSensitiveToWater()));
        living(t, "is_baby", e -> bool(e.isBaby()));
        living(t, "scale", LivingEntity::getScale);
        living(t, "experience_reward", e -> (float) e.getExperienceReward());
        living(t, "hurt_dir", LivingEntity::getHurtDir);
        living(t, "armor_cover_percentage", LivingEntity::getArmorCoverPercentage);
        living(t, "voice_pitch", LivingEntity::getVoicePitch);
        living(t, "jump_boost_power", LivingEntity::getJumpBoostPower);
        living(t, "is_affected_by_potions", e -> bool(e.isAffectedByPotions()));
        living(t, "fall_flying_ticks", e -> (float) e.getFallFlyingTicks());
        living(t, "no_action_time", e -> (float) e.getNoActionTime());

        mob(t, "is_aggressive", m -> bool(m.isAggressive()));
        living(t, "has_target", e -> bool(e instanceof NpcEntity npc && npc.hasTarget()));
        living(t, "is_breaking_block", e -> bool((e instanceof NpcEntity npc && npc.isBreakingBlock())
                || com.dimalab.storymodengine.client.playermodel.VanillaPoseState.isBreaking(e)));
        living(t, "is_player", e -> bool(e instanceof net.minecraft.world.entity.player.Player));
        living(t, "in_boat", e -> bool(e.getVehicle() instanceof net.minecraft.world.entity.vehicle.Boat));
        livingCtx(t, "row_left", (e, c) -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.rowPhase(e, 0, c.partialTick));
        livingCtx(t, "row_right", (e, c) -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.rowPhase(e, 1, c.partialTick));
        living(t, "trident_throw_right", e -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.tridentThrow(e, true));
        living(t, "trident_throw_left", e -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.tridentThrow(e, false));
        living(t, "bow_release_right", e -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.bowRelease(e, true));
        living(t, "bow_release_left", e -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.bowRelease(e, false));
        living(t, "respawn_progress", com.dimalab.storymodengine.client.playermodel.VanillaPoseState::respawnProgress);
        living(t, "dodge_progress", com.dimalab.storymodengine.client.playermodel.Dodge::progress);
        living(t, "dodge_dir", com.dimalab.storymodengine.client.playermodel.Dodge::direction);
        living(t, "is_flying", e -> bool(e instanceof net.minecraft.world.entity.player.Player player && player.getAbilities().flying));
        living(t, "is_eating", e -> bool(e.isUsingItem()
                && (e.getUseItem().getUseAnimation() == net.minecraft.world.item.UseAnim.EAT
                || e.getUseItem().getUseAnimation() == net.minecraft.world.item.UseAnim.DRINK)));
        living(t, "arm_pose_right", com.dimalab.storymodengine.client.playermodel.VanillaPoseState::armPoseRight);
        living(t, "arm_pose_left", com.dimalab.storymodengine.client.playermodel.VanillaPoseState::armPoseLeft);
        living(t, "two_hand_pose", com.dimalab.storymodengine.client.playermodel.VanillaPoseState::twoHandPose);
        living(t, "two_hand_left", com.dimalab.storymodengine.client.playermodel.VanillaPoseState::twoHandLeft);
        living(t, "aim_right", com.dimalab.storymodengine.client.playermodel.VanillaPoseState::aimRight);
        living(t, "aim_left", com.dimalab.storymodengine.client.playermodel.VanillaPoseState::aimLeft);
        living(t, "swing_left", com.dimalab.storymodengine.client.playermodel.VanillaPoseState::swingLeft);
        living(t, "right_holds", e -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.armHolds(e, true));
        living(t, "left_holds", e -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.armHolds(e, false));
        living(t, "right_use", e -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.armUse(e, true));
        living(t, "left_use", e -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.armUse(e, false));
        living(t, "map_in_hand", com.dimalab.storymodengine.client.playermodel.VanillaPoseState::mapInHand);
        living(t, "is_crouching", e -> bool(e.isCrouching()));
        living(t, "is_auto_spin_attack", e -> bool(e.isAutoSpinAttack()));
        living(t, "is_fall_flying_pose", e -> bool(e.getFallFlyingTicks() > 4));
        living(t, "is_first_person", com.dimalab.storymodengine.client.playermodel.VanillaPoseState::isFirstPerson);
        livingCtx(t, "attack_anim", (e, c) -> e.getAttackAnim(c.partialTick));
        livingCtx(t, "swim_amount", (e, c) -> e.getSwimAmount(c.partialTick));
        livingCtx(t, "swim_phase", (e, c) -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.swimPhase(c.limbSwing));
        livingCtx(t, "swim_leg_phase", (e, c) -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.swimLegPhase(c.limbSwing));
        livingCtx(t, "climb_phase", (e, c) -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.climbPhase(e, c.partialTick));
        livingCtx(t, "bow_pull", (e, c) -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.bowPull(e, c.partialTick));
        livingCtx(t, "crossbow_charge", (e, c) -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.crossbowCharge(e, c.partialTick));
        livingCtx(t, "spear_charge", (e, c) -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.spearCharge(e, c.partialTick));
        livingCtx(t, "eat_progress", (e, c) -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.eatProgress(e, c.partialTick));
        livingCtx(t, "brush_phase", (e, c) -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.brushPhase(e, c.partialTick));
        livingCtx(t, "equip_right", (e, c) -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.equip(e, true, c.partialTick));
        livingCtx(t, "equip_left", (e, c) -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.equip(e, false, c.partialTick));
        livingCtx(t, "fp_look_down", (e, c) -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.firstPersonLookDown(e, c.partialTick));
        living(t, "fp_right", e -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.firstPersonArm(e, true));
        living(t, "fp_left", e -> com.dimalab.storymodengine.client.playermodel.VanillaPoseState.firstPersonArm(e, false));
        loco(t, "loco_enabled", l -> bool(l.enabled));
        loco(t, "loco_weight", l -> l.weight);
        loco(t, "loco_speed", l -> l.speed);
        loco(t, "loco_direction", l -> l.direction);
        loco(t, "loco_cardinal", l -> l.cardinalBlend);
        loco(t, "loco_warp", l -> l.warpAngle);
        loco(t, "loco_moving", l -> bool(l.moving));
        loco(t, "loco_has_input", l -> bool(l.hasInput));
        loco(t, "loco_gait", l -> l.gait);
        loco(t, "loco_rotation_mode", l -> l.rotationMode);
        loco(t, "loco_stop_distance", l -> l.stopDistance);
        loco(t, "loco_start_distance", l -> l.startDistance);
        loco(t, "loco_pivot", l -> l.pivot);
        loco(t, "loco_lean_forward", l -> l.leanForward);
        loco(t, "loco_lean_side", l -> l.leanSide);
        loco(t, "loco_in_air", l -> bool(l.inAir));
        loco(t, "loco_vertical_speed", l -> l.verticalSpeed);
        loco(t, "loco_air_time", l -> l.airTime);
        loco(t, "loco_land_phase", l -> l.landPhase);
        loco(t, "loco_land_strength", l -> l.landStrength);
        loco(t, "loco_turn_phase", l -> l.turnPhase);
        loco(t, "loco_turn_angle", l -> l.turnAngle);
        loco(t, "loco_head_yaw", l -> l.headYaw);
        loco(t, "loco_crouching", l -> bool(l.crouching));
        loco(t, "loco_mantle_phase", l -> l.mantlePhase);
        loco(t, "loco_mantle_type", l -> l.mantleType);
        loco(t, "loco_mantle_height", l -> l.mantleHeight);
        mob(t, "is_leashed", m -> bool(m.isLeashed()));
        mob(t, "is_no_ai", m -> bool(m.isNoAi()));
        mob(t, "is_left_handed", m -> bool(m.isLeftHanded()));
        mob(t, "is_persistence_required", m -> bool(m.isPersistenceRequired()));
        mob(t, "has_restriction", m -> bool(m.hasRestriction()));
        mob(t, "restrict_radius", Mob::getRestrictRadius);
        mob(t, "is_within_restriction", m -> bool(m.isWithinRestriction()));

        return Map.copyOf(t);
    }

    private static float bool(boolean value) {
        return value ? 1f : 0f;
    }

    private static void context(Map<String, QueryAccessor> t, String name, QueryAccessor accessor) {
        t.put(name, accessor);
    }

    private static void entity(Map<String, QueryAccessor> t, String name, EntityFloat accessor) {
        t.put(name, ctx -> ctx.entity != null ? accessor.apply(ctx.entity) : ctx.override(name));
    }

    private static void living(Map<String, QueryAccessor> t, String name, LivingFloat accessor) {
        t.put(name, ctx -> ctx.entity != null ? accessor.apply(ctx.entity) : ctx.override(name));
    }

    private static void livingCtx(Map<String, QueryAccessor> t, String name, LivingContextFloat accessor) {
        t.put(name, ctx -> ctx.entity != null ? accessor.apply(ctx.entity, ctx) : ctx.override(name));
    }

    private static void loco(Map<String, QueryAccessor> t, String name, LocomotionFloat accessor) {
        t.put(name, ctx -> ctx.locomotion != null ? accessor.apply(ctx.locomotion) : ctx.override(name));
    }

    private static void mob(Map<String, QueryAccessor> t, String name, MobFloat accessor) {
        t.put(name, ctx -> ctx.entity instanceof Mob m ? accessor.apply(m) : ctx.override(name));
    }
}

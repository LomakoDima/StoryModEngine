package com.dimalab.storymodengine.client.playermodel

import com.dimalab.storymodengine.client.model.RenderFrameClock
import com.dimalab.storymodengine.mixin.client.playermodel.ItemInHandRendererAccessor
import net.minecraft.client.Minecraft
import net.minecraft.client.model.HumanoidModel.ArmPose
import net.minecraft.util.Mth
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.HumanoidArm
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.CrossbowItem
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.UseAnim
import net.minecraftforge.client.extensions.common.IClientItemExtensions

object VanillaPoseState {

    private const val BREAK_MEMORY_TICKS = 8L
    private const val TWO_PI = (Math.PI * 2.0).toFloat()

    private val breaking = HashMap<Int, Long>()

    private class Poses(var right: ArmPose = ArmPose.EMPTY, var left: ArmPose = ArmPose.EMPTY, var frame: Long = -1L)

    private val poseCache = HashMap<Int, Poses>()

    @JvmStatic
    fun noteBreak(breaker: Int, progress: Int) {
        val level = Minecraft.getInstance().level ?: return
        if (progress in 0..9) breaking[breaker] = level.gameTime else breaking.remove(breaker)
    }

    @JvmStatic
    fun isBreaking(entity: LivingEntity): Boolean {
        val minecraft = Minecraft.getInstance()
        if (entity === minecraft.player) return minecraft.gameMode?.isDestroying == true
        val last = breaking[entity.id] ?: return false
        val level = minecraft.level ?: return false
        if (level.gameTime - last > BREAK_MEMORY_TICKS) {
            breaking.remove(entity.id)
            return false
        }
        return true
    }

    fun clear() {
        breaking.clear()
        throws.clear()
        poseCache.clear()
    }

    private fun poses(entity: LivingEntity): Poses {
        val frame = RenderFrameClock.currentFrame()
        val cached = poseCache.getOrPut(entity.id) { Poses() }
        if (cached.frame == frame) return cached
        var main = armPose(entity, InteractionHand.MAIN_HAND)
        var off = armPose(entity, InteractionHand.OFF_HAND)
        if (main.isTwoHanded) off = if (entity.offhandItem.isEmpty) ArmPose.EMPTY else ArmPose.ITEM
        if (entity.mainArm == HumanoidArm.RIGHT) {
            cached.right = main
            cached.left = off
        } else {
            cached.right = off
            cached.left = main
        }
        cached.frame = frame
        if (poseCache.size > 512) poseCache.keys.retainAll { it == entity.id }
        return cached
    }

    private fun armPose(entity: LivingEntity, hand: InteractionHand): ArmPose {
        val stack = entity.getItemInHand(hand)
        if (stack.isEmpty) return ArmPose.EMPTY
        if (entity.usedItemHand == hand && entity.useItemRemainingTicks > 0) {
            when (stack.useAnimation) {
                UseAnim.BLOCK -> return ArmPose.BLOCK
                UseAnim.BOW -> return ArmPose.BOW_AND_ARROW
                UseAnim.SPEAR -> return ArmPose.THROW_SPEAR
                UseAnim.CROSSBOW -> return ArmPose.CROSSBOW_CHARGE
                UseAnim.SPYGLASS -> return ArmPose.SPYGLASS
                UseAnim.TOOT_HORN -> return ArmPose.TOOT_HORN
                UseAnim.BRUSH -> return ArmPose.BRUSH
                else -> Unit
            }
        } else if (!entity.swinging && stack.item is CrossbowItem && CrossbowItem.isCharged(stack)) {
            return ArmPose.CROSSBOW_HOLD
        }
        val forge = runCatching { IClientItemExtensions.of(stack).getArmPose(entity, hand, stack) }.getOrNull()
        return forge ?: ArmPose.ITEM
    }

    @JvmStatic
    fun armPoseRight(entity: LivingEntity): Float = poses(entity).right.ordinal.toFloat()

    @JvmStatic
    fun armPoseLeft(entity: LivingEntity): Float = poses(entity).left.ordinal.toFloat()

    @JvmStatic
    fun twoHandPose(entity: LivingEntity): Float {
        val poses = poses(entity)
        return when {
            poses.right.isTwoHanded -> poses.right.ordinal.toFloat()
            poses.left.isTwoHanded -> poses.left.ordinal.toFloat()
            else -> 0f
        }
    }

    @JvmStatic
    fun twoHandLeft(entity: LivingEntity): Float {
        val poses = poses(entity)
        return if (!poses.right.isTwoHanded && poses.left.isTwoHanded) 1f else 0f
    }

    private fun aiming(pose: ArmPose): Boolean =
        pose == ArmPose.BOW_AND_ARROW || pose == ArmPose.CROSSBOW_HOLD || pose == ArmPose.SPYGLASS || pose == ArmPose.TOOT_HORN

    @JvmStatic
    fun aimRight(entity: LivingEntity): Float {
        val poses = poses(entity)
        return if (aiming(poses.right) || poses.left == ArmPose.BOW_AND_ARROW || poses.left == ArmPose.CROSSBOW_HOLD || bowReleasing(entity)) 1f else 0f
    }

    @JvmStatic
    fun aimLeft(entity: LivingEntity): Float {
        val poses = poses(entity)
        return if (aiming(poses.left) || poses.right == ArmPose.BOW_AND_ARROW || poses.right == ArmPose.CROSSBOW_HOLD || bowReleasing(entity)) 1f else 0f
    }

    @JvmStatic
    fun swingLeft(entity: LivingEntity): Float {
        val arm = if (entity.swingingArm == InteractionHand.MAIN_HAND) entity.mainArm else entity.mainArm.opposite
        return if (arm == HumanoidArm.LEFT) 1f else 0f
    }

    private fun handOf(entity: LivingEntity, rightArm: Boolean): InteractionHand {
        val mainIsRight = entity.mainArm == HumanoidArm.RIGHT
        return if (rightArm == mainIsRight) InteractionHand.MAIN_HAND else InteractionHand.OFF_HAND
    }

    @JvmStatic
    fun armHolds(entity: LivingEntity, rightArm: Boolean): Float =
        if (entity.getItemInHand(handOf(entity, rightArm)).isEmpty) 0f else 1f

    @JvmStatic
    fun armUse(entity: LivingEntity, rightArm: Boolean): Float {
        if (!entity.isUsingItem || entity.useItemRemainingTicks <= 0) return 0f
        if (entity.usedItemHand != handOf(entity, rightArm)) return 0f
        return (entity.useItem.useAnimation.ordinal + 1).toFloat()
    }

    @JvmStatic
    fun mapInHand(entity: LivingEntity): Float =
        if (entity.mainHandItem.`is`(Items.FILLED_MAP) || entity.offhandItem.`is`(Items.FILLED_MAP)) 1f else 0f

    private fun usedTicks(entity: LivingEntity, partialTick: Float): Float {
        if (!entity.isUsingItem) return 0f
        return entity.useItem.useDuration - (entity.useItemRemainingTicks - partialTick + 1f)
    }

    @JvmStatic
    fun bowPull(entity: LivingEntity, partialTick: Float): Float {
        val seconds = usedTicks(entity, partialTick) / 20f
        return ((seconds * seconds + seconds * 2f) / 3f).coerceIn(0f, 1f)
    }

    @JvmStatic
    fun crossbowCharge(entity: LivingEntity, partialTick: Float): Float {
        if (!entity.isUsingItem || entity.useItem.item !is CrossbowItem) return 0f
        val duration = CrossbowItem.getChargeDuration(entity.useItem).toFloat().coerceAtLeast(1f)
        return (usedTicks(entity, partialTick) / duration).coerceIn(0f, 1f)
    }

    @JvmStatic
    fun spearCharge(entity: LivingEntity, partialTick: Float): Float = (usedTicks(entity, partialTick) / 10f).coerceIn(0f, 1f)

    @JvmStatic
    fun eatProgress(entity: LivingEntity, partialTick: Float): Float {
        if (!entity.isUsingItem) return 0f
        val duration = entity.useItem.useDuration.toFloat().coerceAtLeast(1f)
        return (1f - (entity.useItemRemainingTicks - partialTick + 1f) / duration).coerceIn(0f, 1f)
    }

    @JvmStatic
    fun brushPhase(entity: LivingEntity, partialTick: Float): Float {
        if (!entity.isUsingItem) return 0f
        val ticks = (entity.useItemRemainingTicks % 10).toFloat() - partialTick + 1f
        return (1f - ticks / 10f).let { it - Mth.floor(it) }
    }

    @JvmStatic
    fun swimPhase(limbSwing: Float): Float = (limbSwing % 26f).let { if (it < 0f) it + 26f else it } / 26f

    @JvmStatic
    fun swimLegPhase(limbSwing: Float): Float {
        val cycles = limbSwing * 0.33333334f / TWO_PI
        return cycles - Mth.floor(cycles)
    }

    @JvmStatic
    fun climbPhase(entity: LivingEntity, partialTick: Float): Float {
        val y = Mth.lerp(partialTick.toDouble(), entity.yo, entity.y)
        return (y - Math.floor(y)).toFloat()
    }

    @JvmStatic
    fun equip(entity: LivingEntity, rightArm: Boolean, partialTick: Float): Float {
        val minecraft = Minecraft.getInstance()
        if (entity !== minecraft.player) return 0f
        val accessor = minecraft.entityRenderDispatcher.itemInHandRenderer as ItemInHandRendererAccessor
        val main = handOf(entity, rightArm) == InteractionHand.MAIN_HAND
        val height = if (main) {
            Mth.lerp(partialTick, accessor.`storymodengine$oMainHandHeight`(), accessor.`storymodengine$mainHandHeight`())
        } else {
            Mth.lerp(partialTick, accessor.`storymodengine$oOffHandHeight`(), accessor.`storymodengine$offHandHeight`())
        }
        return 1f - height
    }

    @JvmStatic
    fun isFirstPerson(entity: LivingEntity): Float = if (FirstPersonBody.isRendering(entity)) 1f else 0f

    @JvmStatic
    fun firstPersonLookDown(entity: LivingEntity, partialTick: Float): Float =
        ((entity.getViewXRot(partialTick) - FirstPersonArms.LOOK_DOWN_START) /
            (FirstPersonArms.LOOK_DOWN_END - FirstPersonArms.LOOK_DOWN_START)).coerceIn(0f, 1f)

    @JvmStatic
    fun firstPersonArm(entity: LivingEntity, rightArm: Boolean): Float {
        if (!FirstPersonBody.isRendering(entity) || entity !is net.minecraft.client.player.AbstractClientPlayer) return 0f
        return if (FirstPersonHands.forArm(entity, rightArm, Minecraft.getInstance().frameTime) != null) 1f else 0f
    }

    private class Throw {
        var spear = false
        var right = true
        var charge = 0
        var start = -1L
        var frame = -1L
    }

    private class BowShot {
        var drawing = false
        var right = true
        var charge = 0
        var start = -1L
        var frame = -1L
    }

    private val shots = HashMap<Int, BowShot>()
    private const val BOW_RELEASE_NANOS = 450_000_000L
    private const val BOW_MIN_CHARGE_TICKS = 3

    private val throws = HashMap<Int, Throw>()
    private const val THROW_NANOS = 500_000_000L
    private const val RESPAWN_NANOS = 1_600_000_000L
    private var respawnStart = -1L

    @JvmStatic
    fun noteRespawn() {
        respawnStart = System.nanoTime()
    }

    @JvmStatic
    fun respawnProgress(entity: LivingEntity): Float {
        if (entity !== Minecraft.getInstance().player || respawnStart < 0L) return 1f
        val progress = (System.nanoTime() - respawnStart).toFloat() / RESPAWN_NANOS
        if (progress >= 1f) respawnStart = -1L
        return progress.coerceIn(0f, 1f)
    }

    private fun bowShot(entity: LivingEntity): BowShot {
        val state = shots.getOrPut(entity.id) { BowShot() }
        val frame = RenderFrameClock.currentFrame()
        if (state.frame != frame) {
            state.frame = frame
            val drawing = entity.isUsingItem && entity.useItem.useAnimation == UseAnim.BOW
            if (drawing) {
                state.drawing = true
                state.right = (if (entity.usedItemHand == InteractionHand.MAIN_HAND) entity.mainArm else entity.mainArm.opposite) == HumanoidArm.RIGHT
                state.charge = entity.ticksUsingItem
                state.start = -1L
            } else if (state.drawing) {
                state.drawing = false
                if (state.charge >= BOW_MIN_CHARGE_TICKS) state.start = System.nanoTime()
            }
            if (shots.size > 256) shots.keys.retainAll { it == entity.id }
        }
        return state
    }

    private fun bowProgress(state: BowShot): Float {
        if (state.start < 0L) return 0f
        val progress = (System.nanoTime() - state.start).toFloat() / BOW_RELEASE_NANOS
        if (progress >= 1f) {
            state.start = -1L
            return 0f
        }
        return progress.coerceAtLeast(0.0001f)
    }

    @JvmStatic
    fun bowRelease(entity: LivingEntity, rightArm: Boolean): Float {
        val state = bowShot(entity)
        if (state.right != rightArm) return 0f
        return bowProgress(state)
    }

    private fun bowReleasing(entity: LivingEntity): Boolean {
        val state = bowShot(entity)
        return state.start >= 0L && bowProgress(state) > 0f
    }

    @JvmStatic
    fun tridentThrow(entity: LivingEntity, rightArm: Boolean): Float {
        val state = throws.getOrPut(entity.id) { Throw() }
        val frame = RenderFrameClock.currentFrame()
        if (state.frame != frame) {
            state.frame = frame
            val spear = entity.isUsingItem && entity.useItem.useAnimation == UseAnim.SPEAR
            if (spear) {
                state.spear = true
                state.right = (if (entity.usedItemHand == InteractionHand.MAIN_HAND) entity.mainArm else entity.mainArm.opposite) == HumanoidArm.RIGHT
                state.charge = entity.ticksUsingItem
            } else if (state.spear) {
                state.spear = false
                if (state.charge >= 10) state.start = System.nanoTime()
            }
            if (throws.size > 256) throws.keys.retainAll { it == entity.id }
        }
        if (state.start < 0L || state.right != rightArm) return 0f
        val progress = (System.nanoTime() - state.start).toFloat() / THROW_NANOS
        if (progress >= 1f) {
            state.start = -1L
            return 0f
        }
        return progress.coerceAtLeast(0.0001f)
    }

    @JvmStatic
    fun rowPhase(entity: LivingEntity, side: Int, partialTick: Float): Float {
        val boat = entity.vehicle as? net.minecraft.world.entity.vehicle.Boat ?: return 0f
        val cycles = boat.getRowingTime(side, partialTick) / TWO_PI
        return cycles - Mth.floor(cycles)
    }

    @JvmStatic
    fun stackOf(entity: LivingEntity, rightArm: Boolean): ItemStack = entity.getItemInHand(handOf(entity, rightArm))
}

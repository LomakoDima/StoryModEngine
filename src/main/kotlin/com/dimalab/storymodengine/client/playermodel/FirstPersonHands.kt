package com.dimalab.storymodengine.client.playermodel

import com.dimalab.storymodengine.client.model.RenderFrameClock
import com.dimalab.storymodengine.mixin.client.playermodel.ItemInHandRendererAccessor
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.math.Axis
import net.minecraft.client.Minecraft
import net.minecraft.client.player.AbstractClientPlayer
import net.minecraft.util.Mth
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.HumanoidArm
import net.minecraft.world.item.CrossbowItem
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.UseAnim
import net.minecraftforge.client.extensions.common.IClientItemExtensions
import org.joml.Matrix4f
import org.joml.Vector3f

object FirstPersonHands {

    class Hand(
        val hand: InteractionHand,
        val arm: HumanoidArm,
        val stack: ItemStack,
        val item: Matrix4f?,
        val target: Vector3f,
        val rest: Vector3f,
        val shoulder: Vector3f? = null,
        val extend: Boolean = false,
    ) {
        val right: Boolean get() = arm == HumanoidArm.RIGHT
    }

    private const val PI = Math.PI.toFloat()

    private var frame = -1L
    private var cached: List<Hand> = emptyList()

    fun hands(player: AbstractClientPlayer, partialTick: Float): List<Hand> {
        val now = RenderFrameClock.currentFrame()
        if (now == frame) return cached
        frame = now
        cached = compute(player, partialTick)
        return cached
    }

    fun forArm(player: AbstractClientPlayer, right: Boolean, partialTick: Float): Hand? =
        hands(player, partialTick).firstOrNull { it.right == right }

    private fun compute(player: AbstractClientPlayer, partialTick: Float): List<Hand> {
        if (player.isScoping || player.isVisuallySwimming) return emptyList()
        if ((player as? net.minecraft.client.player.LocalPlayer)?.isHandsBusy == true) return emptyList()
        val minecraft = Minecraft.getInstance()
        val renderer = minecraft.entityRenderDispatcher.itemInHandRenderer as ItemInHandRendererAccessor
        val main = renderer.`storymodengine$mainHandItem`()
        val off = renderer.`storymodengine$offHandItem`()
        if (main.`is`(Items.FILLED_MAP) || off.`is`(Items.FILLED_MAP)) return emptyList()
        val attack = player.getAttackAnim(partialTick)
        val swinging = player.swingingArm ?: InteractionHand.MAIN_HAND
        val (renderMain, renderOff) = selection(player)
        val local = player as? net.minecraft.client.player.LocalPlayer
        val swayX = if (local == null) 0f else (local.getViewXRot(partialTick) - Mth.lerp(partialTick, local.xBobO, local.xBob)) * 0.1f
        val swayY = if (local == null) 0f else (local.getViewYRot(partialTick) - Mth.lerp(partialTick, local.yBobO, local.yBob)) * 0.1f
        val out = ArrayList<Hand>(2)
        if (renderMain) {
            val equip = 1f - Mth.lerp(partialTick, renderer.`storymodengine$oMainHandHeight`(), renderer.`storymodengine$mainHandHeight`())
            hand(player, partialTick, InteractionHand.MAIN_HAND, if (swinging == InteractionHand.MAIN_HAND) attack else 0f, main, equip, swayX, swayY)?.let(out::add)
        }
        if (renderOff) {
            val equip = 1f - Mth.lerp(partialTick, renderer.`storymodengine$oOffHandHeight`(), renderer.`storymodengine$offHandHeight`())
            hand(player, partialTick, InteractionHand.OFF_HAND, if (swinging == InteractionHand.OFF_HAND) attack else 0f, off, equip, swayX, swayY)?.let(out::add)
        }
        if (out.size == 1) assist(player, partialTick, out[0])?.let(out::add)
        return out
    }

    private fun assist(player: AbstractClientPlayer, partialTick: Float, held: Hand): Hand? {
        val matrix = held.item ?: return null
        val side = if (held.right) 1f else -1f
        val origin = matrix.transformPosition(Vector3f())
        val stack = held.stack
        val using = player.isUsingItem && player.usedItemHand == held.hand
        val offset = when {
            stack.`is`(Items.BOW) && using -> {
                val used = stack.useDuration - (player.useItemRemainingTicks - partialTick + 1f)
                var pull = used / 20f
                pull = ((pull * pull + pull * 2f) / 3f).coerceIn(0f, 1f)
                Vector3f(-0.22f * side, 0.07f, 0.08f + 0.2f * pull)
            }
            stack.item is CrossbowItem && using -> {
                val used = stack.useDuration - (player.useItemRemainingTicks - partialTick + 1f)
                val charge = (used / CrossbowItem.getChargeDuration(stack).coerceAtLeast(1)).coerceIn(0f, 1f)
                Vector3f(-0.14f * side, 0.06f, -0.12f + 0.22f * charge)
            }
            stack.item is CrossbowItem && CrossbowItem.isCharged(stack) -> Vector3f(-0.1f * side, -0.06f, -0.2f)
            else -> return null
        }
        val target = Vector3f(origin).add(offset)
        val arm = if (held.right) HumanoidArm.LEFT else HumanoidArm.RIGHT
        val otherSide = -side
        val shoulder = Vector3f(target).add(0.3f * otherSide, -0.34f, 0.2f)
        val hand = if (held.hand == InteractionHand.MAIN_HAND) InteractionHand.OFF_HAND else InteractionHand.MAIN_HAND
        return Hand(hand, arm, ItemStack.EMPTY, null, target, target, shoulder, false)
    }

    private fun selection(player: AbstractClientPlayer): Pair<Boolean, Boolean> {
        val main = player.mainHandItem
        val off = player.offhandItem
        val bow = main.`is`(Items.BOW) || off.`is`(Items.BOW)
        val crossbow = main.`is`(Items.CROSSBOW) || off.`is`(Items.CROSSBOW)
        if (!bow && !crossbow) return true to true
        if (player.isUsingItem) {
            val using = player.useItem
            val hand = player.usedItemHand
            if (!using.`is`(Items.BOW) && !using.`is`(Items.CROSSBOW)) {
                return if (hand == InteractionHand.MAIN_HAND && chargedCrossbow(off)) true to false else true to true
            }
            return (hand == InteractionHand.MAIN_HAND) to (hand == InteractionHand.OFF_HAND)
        }
        return if (chargedCrossbow(main)) true to false else true to true
    }

    private fun chargedCrossbow(stack: ItemStack): Boolean = stack.`is`(Items.CROSSBOW) && CrossbowItem.isCharged(stack)

    private fun base(swayX: Float, swayY: Float): PoseStack {
        val stack = PoseStack()
        stack.mulPose(Axis.XP.rotationDegrees(swayX))
        stack.mulPose(Axis.YP.rotationDegrees(swayY))
        return stack
    }

    private fun hand(
        player: AbstractClientPlayer, partialTick: Float, hand: InteractionHand, swing: Float, stack: ItemStack,
        equip: Float, swayX: Float, swayY: Float,
    ): Hand? {
        val main = hand == InteractionHand.MAIN_HAND
        val arm = if (main) player.mainArm else player.mainArm.opposite
        val side = if (arm == HumanoidArm.RIGHT) 1f else -1f
        if (stack.isEmpty) {
            if (!main || player.isInvisible) return null
            val pose = base(swayX, swayY)
            playerArm(pose, equip, swing, side)
            val shoulder = pose.last().pose().transformPosition(Vector3f(-0.3125f * side, 0.125f, 0f))
            val fist = fist(pose, side)
            return Hand(hand, arm, stack, null, fist, fist, shoulder, true)
        }
        val pose = base(swayX, swayY)
        itemTransform(player, partialTick, hand, arm, swing, stack, equip, pose)
        val restPose = base(swayX, swayY)
        armTransform(restPose, arm, 0f)
        val matrix = Matrix4f(pose.last().pose())
        return Hand(hand, arm, stack, matrix, matrix.transformPosition(Vector3f()), restPose.last().pose().transformPosition(Vector3f()))
    }

    private fun fist(pose: PoseStack, side: Float): Vector3f =
        pose.last().pose().transformPosition(Vector3f(-0.375f * side, 0.72f, 0f))

    private fun playerArm(pose: PoseStack, equip: Float, swing: Float, side: Float) {
        val root = Mth.sqrt(swing)
        val f2 = -0.3f * Mth.sin(root * PI)
        val f3 = 0.4f * Mth.sin(root * PI * 2f)
        val f4 = -0.4f * Mth.sin(swing * PI)
        pose.translate(side * (f2 + 0.64000005f), f3 - 0.6f + equip * -0.6f, f4 - 0.71999997f)
        pose.mulPose(Axis.YP.rotationDegrees(side * 45f))
        val f5 = Mth.sin(swing * swing * PI)
        val f6 = Mth.sin(root * PI)
        pose.mulPose(Axis.YP.rotationDegrees(side * f6 * 70f))
        pose.mulPose(Axis.ZP.rotationDegrees(side * f5 * -20f))
        pose.translate(side * -1f, 3.6f, 3.5f)
        pose.mulPose(Axis.ZP.rotationDegrees(side * 120f))
        pose.mulPose(Axis.XP.rotationDegrees(200f))
        pose.mulPose(Axis.YP.rotationDegrees(side * -135f))
        pose.translate(side * 5.6f, 0f, 0f)
    }

    private fun armTransform(pose: PoseStack, arm: HumanoidArm, equip: Float) {
        val side = if (arm == HumanoidArm.RIGHT) 1f else -1f
        pose.translate(side * 0.56f, -0.52f + equip * -0.6f, -0.72f)
    }

    private fun attackTransform(pose: PoseStack, arm: HumanoidArm, swing: Float) {
        val side = if (arm == HumanoidArm.RIGHT) 1f else -1f
        val f = Mth.sin(swing * swing * PI)
        pose.mulPose(Axis.YP.rotationDegrees(side * (45f + f * -20f)))
        val f1 = Mth.sin(Mth.sqrt(swing) * PI)
        pose.mulPose(Axis.ZP.rotationDegrees(side * f1 * -20f))
        pose.mulPose(Axis.XP.rotationDegrees(f1 * -80f))
        pose.mulPose(Axis.YP.rotationDegrees(side * -45f))
    }

    private fun swingTranslate(pose: PoseStack, side: Float, swing: Float) {
        val f5 = -0.4f * Mth.sin(Mth.sqrt(swing) * PI)
        val f6 = 0.2f * Mth.sin(Mth.sqrt(swing) * PI * 2f)
        val f10 = -0.2f * Mth.sin(swing * PI)
        pose.translate(side * f5, f6, f10)
    }

    private fun itemTransform(
        player: AbstractClientPlayer, partialTick: Float, hand: InteractionHand, arm: HumanoidArm, swing: Float,
        stack: ItemStack, equip: Float, pose: PoseStack,
    ) {
        val main = hand == InteractionHand.MAIN_HAND
        val side = if (arm == HumanoidArm.RIGHT) 1f else -1f
        val using = player.isUsingItem && player.useItemRemainingTicks > 0 && player.usedItemHand == hand
        if (stack.item is CrossbowItem) {
            if (using) {
                armTransform(pose, arm, equip)
                pose.translate(side * -0.4785682f, -0.094387f, 0.05731531f)
                pose.mulPose(Axis.XP.rotationDegrees(-11.935f))
                pose.mulPose(Axis.YP.rotationDegrees(side * 65.3f))
                pose.mulPose(Axis.ZP.rotationDegrees(side * -9.785f))
                val used = stack.useDuration - (player.useItemRemainingTicks - partialTick + 1f)
                val charge = (used / CrossbowItem.getChargeDuration(stack).coerceAtLeast(1)).coerceAtMost(1f)
                if (charge > 0.1f) {
                    pose.translate(0f, Mth.sin((used - 0.1f) * 1.3f) * (charge - 0.1f) * 0.004f, 0f)
                }
                pose.translate(0f, 0f, charge * 0.04f)
                pose.scale(1f, 1f, 1f + charge * 0.2f)
                pose.mulPose(Axis.YN.rotationDegrees(side * 45f))
            } else {
                swingTranslate(pose, side, swing)
                armTransform(pose, arm, equip)
                attackTransform(pose, arm, swing)
                if (CrossbowItem.isCharged(stack) && swing < 0.001f && main) {
                    pose.translate(side * -0.641864f, 0f, 0f)
                    pose.mulPose(Axis.YP.rotationDegrees(side * 10f))
                }
            }
            return
        }
        if (IClientItemExtensions.of(stack).applyForgeHandTransform(pose, Minecraft.getInstance().player, arm, stack, partialTick, equip, swing)) {
            return
        }
        if (using) {
            when (stack.useAnimation) {
                UseAnim.EAT, UseAnim.DRINK -> {
                    eatTransform(player, pose, partialTick, side, stack)
                    armTransform(pose, arm, equip)
                }
                UseAnim.BOW -> {
                    armTransform(pose, arm, equip)
                    pose.translate(side * -0.2785682f, 0.18344387f, 0.15731531f)
                    pose.mulPose(Axis.XP.rotationDegrees(-13.935f))
                    pose.mulPose(Axis.YP.rotationDegrees(side * 35.3f))
                    pose.mulPose(Axis.ZP.rotationDegrees(side * -9.785f))
                    val used = stack.useDuration - (player.useItemRemainingTicks - partialTick + 1f)
                    var pull = used / 20f
                    pull = ((pull * pull + pull * 2f) / 3f).coerceAtMost(1f)
                    if (pull > 0.1f) pose.translate(0f, Mth.sin((used - 0.1f) * 1.3f) * (pull - 0.1f) * 0.004f, 0f)
                    pose.translate(0f, 0f, pull * 0.04f)
                    pose.scale(1f, 1f, 1f + pull * 0.2f)
                    pose.mulPose(Axis.YN.rotationDegrees(side * 45f))
                }
                UseAnim.SPEAR -> {
                    armTransform(pose, arm, equip)
                    pose.translate(side * -0.5f, 0.7f, 0.1f)
                    pose.mulPose(Axis.XP.rotationDegrees(-55f))
                    pose.mulPose(Axis.YP.rotationDegrees(side * 35.3f))
                    pose.mulPose(Axis.ZP.rotationDegrees(side * -9.785f))
                    val used = stack.useDuration - (player.useItemRemainingTicks - partialTick + 1f)
                    val charge = (used / 10f).coerceAtMost(1f)
                    if (charge > 0.1f) pose.translate(0f, Mth.sin((used - 0.1f) * 1.3f) * (charge - 0.1f) * 0.004f, 0f)
                    pose.translate(0f, 0f, charge * 0.2f)
                    pose.scale(1f, 1f, 1f + charge * 0.2f)
                    pose.mulPose(Axis.YN.rotationDegrees(side * 45f))
                }
                UseAnim.BRUSH -> brushTransform(player, pose, partialTick, arm, equip)
                else -> armTransform(pose, arm, equip)
            }
            return
        }
        if (player.isAutoSpinAttack) {
            armTransform(pose, arm, equip)
            pose.translate(side * -0.4f, 0.8f, 0.3f)
            pose.mulPose(Axis.YP.rotationDegrees(side * 65f))
            pose.mulPose(Axis.ZP.rotationDegrees(side * -85f))
            return
        }
        swingTranslate(pose, side, swing)
        armTransform(pose, arm, equip)
        attackTransform(pose, arm, swing)
    }

    private fun eatTransform(player: AbstractClientPlayer, pose: PoseStack, partialTick: Float, side: Float, stack: ItemStack) {
        val remaining = player.useItemRemainingTicks - partialTick + 1f
        val fraction = remaining / stack.useDuration
        if (fraction < 0.8f) {
            pose.translate(0f, Mth.abs(Mth.cos(remaining / 4f * PI) * 0.1f), 0f)
        }
        val reach = 1f - Math.pow(fraction.toDouble(), 27.0).toFloat()
        pose.translate(reach * 0.6f * side, reach * -0.5f, 0f)
        pose.mulPose(Axis.YP.rotationDegrees(side * reach * 90f))
        pose.mulPose(Axis.XP.rotationDegrees(reach * 10f))
        pose.mulPose(Axis.ZP.rotationDegrees(side * reach * 30f))
    }

    private fun brushTransform(player: AbstractClientPlayer, pose: PoseStack, partialTick: Float, arm: HumanoidArm, equip: Float) {
        armTransform(pose, arm, equip)
        val ticks = (player.useItemRemainingTicks % 10).toFloat() - partialTick + 1f
        val phase = 1f - ticks / 10f
        val swing = -15f + 75f * Mth.cos(phase * 2f * PI)
        if (arm != HumanoidArm.RIGHT) {
            pose.translate(0.1, 0.83, 0.35)
            pose.mulPose(Axis.XP.rotationDegrees(-80f))
            pose.mulPose(Axis.YP.rotationDegrees(-90f))
            pose.mulPose(Axis.XP.rotationDegrees(swing))
            pose.translate(-0.3, 0.22, 0.35)
        } else {
            pose.translate(-0.25, 0.22, 0.35)
            pose.mulPose(Axis.XP.rotationDegrees(-80f))
            pose.mulPose(Axis.YP.rotationDegrees(90f))
            pose.mulPose(Axis.ZP.rotationDegrees(0f))
            pose.mulPose(Axis.XP.rotationDegrees(swing))
        }
    }
}

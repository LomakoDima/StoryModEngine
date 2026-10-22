package com.dimalab.storymodengine.client.playermodel

import com.dimalab.storymodengine.client.model.ModelInstance
import com.dimalab.storymodengine.client.model.RuntimeNode
import com.dimalab.storymodengine.client.model.ik.TwoBoneIk
import net.minecraft.client.player.AbstractClientPlayer
import net.minecraft.world.entity.LivingEntity
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f

object FirstPersonArms {

    const val LOOK_DOWN_START = 40f
    const val LOOK_DOWN_END = 70f

    private val SHOULDER = Vector3f(0.38f, -0.62f, -0.40f)
    private const val FOLLOW = 0.6f
    private const val FRUSTUM_MARGIN = 0.08f

    private val corrections = HashMap<Boolean, Vector3f>()

    fun itemCorrection(right: Boolean): Vector3f? = corrections[right]

    private val inverse = Matrix4f()
    private val viewAnchor = Matrix4f()
    private val bodyAnchor = Matrix4f()
    private val blended = Matrix4f()
    private val bodyTranslation = Vector3f()
    private val viewTranslation = Vector3f()
    private val bodyRotation = Quaternionf()
    private val viewRotation = Quaternionf()
    private val viewScale = Vector3f()

    fun itemsInView(entity: LivingEntity, partialTick: Float): Boolean =
        VanillaPoseState.firstPersonLookDown(entity, partialTick) < 0.5f

    fun apply(instance: ModelInstance, modelToView: Matrix4f, entity: LivingEntity, partialTick: Float) {
        val player = entity as? AbstractClientPlayer ?: return
        val lookDown = VanillaPoseState.firstPersonLookDown(entity, partialTick)
        if (lookDown >= 1f) return
        modelToView.getScale(viewScale)
        inverse.set(modelToView).invert()
        val bones = instance.nodesByName()
        val hands = FirstPersonHands.hands(player, partialTick)
        corrections.clear()
        for (hand in hands) {
            val arm = bones[if (hand.right) "RightArm" else "LeftArm"] ?: continue
            val forearm = bones[if (hand.right) "RightHand" else "LeftHand"] ?: continue
            val grip = bones[if (hand.right) "RightHandItem" else "LeftHandItem"] ?: continue
            anchor(arm, forearm, grip, hand.right, hand.target, hand.rest, hand.shoulder, hand.extend, 1f - lookDown, viewScale.x)
            if (hand.item != null) {
                val reached = Matrix4f(modelToView).mul(grip.globalMatrix()).transformPosition(Vector3f())
                corrections[hand.right] = reached.sub(hand.target)
            }
        }
    }

    fun anchor(
        arm: RuntimeNode, forearm: RuntimeNode, grip: RuntimeNode, right: Boolean, handTarget: Vector3f, rest: Vector3f,
        vanillaShoulder: Vector3f?, weight: Float, scale: Float, modelToView: Matrix4f,
    ) {
        inverse.set(modelToView).invert()
        anchor(arm, forearm, grip, right, handTarget, rest, vanillaShoulder, vanillaShoulder != null, weight, scale)
    }

    private fun anchor(
        arm: RuntimeNode, forearm: RuntimeNode, grip: RuntimeNode, right: Boolean, handTarget: Vector3f, rest: Vector3f,
        vanillaShoulder: Vector3f?, extend: Boolean, weight: Float, scale: Float,
    ) {
        val parent = arm.parent() ?: return
        val side = if (right) 1f else -1f
        val upper = Vector3f(forearm.definition().bindTranslation())
        val lower = Vector3f(grip.definition().bindTranslation())
        val shoulder: Vector3f
        val target: Vector3f
        if (vanillaShoulder != null && extend) {
            shoulder = Vector3f(vanillaShoulder)
            val reach = (upper.length() + lower.length()) * 0.97f
            target = Vector3f(handTarget).sub(shoulder).normalize().mul(reach)
        } else {
            shoulder = if (vanillaShoulder != null) {
                Vector3f(vanillaShoulder)
            } else {
                Vector3f(SHOULDER.x * side, SHOULDER.y, SHOULDER.z).add(Vector3f(handTarget).sub(rest).mul(FOLLOW))
            }
            keepBelowView(shoulder)
            target = Vector3f(handTarget).sub(shoulder).div(scale)
        }
        val pole = Vector3f(0.7f * side, -1f, 0.25f)
        val (armRotation, forearmRotation) = solve(upper, lower, target, pole)

        viewAnchor.translation(shoulder).scale(scale)
        Matrix4f(inverse).mul(viewAnchor, viewAnchor)
        bodyAnchor.set(parent.globalMatrix()).translate(arm.definition().bindTranslation())

        bodyAnchor.getTranslation(bodyTranslation)
        viewAnchor.getTranslation(viewTranslation)
        bodyAnchor.getUnnormalizedRotation(bodyRotation).normalize()
        viewAnchor.getUnnormalizedRotation(viewRotation).normalize()
        bodyTranslation.lerp(viewTranslation, weight)
        bodyRotation.slerp(viewRotation, weight)

        arm.rotation().slerp(Quaternionf(arm.definition().bindRotation()).mul(armRotation), weight).normalize()
        forearm.rotation().slerp(Quaternionf(forearm.definition().bindRotation()).mul(forearmRotation), weight).normalize()
        blended.translationRotateScale(bodyTranslation, bodyRotation, arm.scale()).rotate(arm.rotation())
        arm.updateHierarchyAt(blended)
    }

    private fun keepBelowView(shoulder: Vector3f) {
        if (shoulder.z >= 0f) return
        val fov = runCatching { net.minecraft.client.Minecraft.getInstance().options.fov().get().toDouble() }.getOrDefault(70.0)
        val limit = -Math.tan(Math.toRadians(fov / 2.0)).toFloat() * -shoulder.z - FRUSTUM_MARGIN
        if (shoulder.y > limit) shoulder.y = limit
    }

    fun solve(upper: Vector3f, lower: Vector3f, target: Vector3f, pole: Vector3f): Pair<Quaternionf, Quaternionf> {
        val armRotation = Quaternionf()
        val forearmLocal = Quaternionf()
        TwoBoneIk.solveLocal(upper, lower, target, pole, armRotation, forearmLocal)
        return armRotation to forearmLocal
    }
}

package com.dimalab.storymodengine.client.playermodel

import com.dimalab.storymodengine.client.model.ModelInstance
import com.dimalab.storymodengine.client.model.RuntimeNode
import net.minecraft.client.player.AbstractClientPlayer
import net.minecraft.world.entity.LivingEntity
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f
import kotlin.math.acos
import kotlin.math.sin
import kotlin.math.cos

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
        diagnose(instance, modelToView, player, partialTick, lookDown, hands)
    }

    private var lastLog = 0L

    private fun diagnose(
        instance: ModelInstance, modelToView: Matrix4f, player: AbstractClientPlayer, partialTick: Float, lookDown: Float,
        hands: List<FirstPersonHands.Hand>,
    ) {
        val now = System.currentTimeMillis()
        if (now - lastLog < 1000L) return
        lastLog = now
        val log = com.dimalab.storymodengine.common.logging.EngineLog.channel("FirstPerson")
        fun view(name: String): String {
            val node = instance.nodesByName()[name] ?: return "$name=-"
            val p = Matrix4f(modelToView).mul(node.globalMatrix()).transformPosition(Vector3f())
            return String.format(java.util.Locale.ROOT, "%s=(%.2f %.2f %.2f)", name, p.x, p.y, p.z)
        }
        log.info(
            "[FP] model={} pitch={} lookDown={} scale={} m2v.t=({} {} {}) hands={}",
            instance.definition().id(), String.format(java.util.Locale.ROOT, "%.1f", player.getViewXRot(partialTick)),
            String.format(java.util.Locale.ROOT, "%.2f", lookDown), String.format(java.util.Locale.ROOT, "%.4f", viewScale.x),
            String.format(java.util.Locale.ROOT, "%.2f", modelToView.m30()), String.format(java.util.Locale.ROOT, "%.2f", modelToView.m31()),
            String.format(java.util.Locale.ROOT, "%.2f", modelToView.m32()),
            hands.joinToString { "${if (it.right) "R" else "L"}:${it.stack.item} t=${fmt(it.target)} rest=${fmt(it.rest)} sh=${it.shoulder?.let(::fmt)}" },
        )
        log.info(
            "[FP] {} {} {} {} {} {} {} {} {}",
            view("Head"), view("BodyUp"), view("RightArm"), view("RightHand"), view("RightHandItem"),
            view("LeftArm"), view("LeftHand"), view("LeftHandItem"), view("chestplateRightPart"),
        )
    }

    private fun fmt(v: Vector3f): String = String.format(java.util.Locale.ROOT, "(%.2f %.2f %.2f)", v.x, v.y, v.z)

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
        val a = upper.length()
        val b = lower.length()
        val distance = target.length().coerceIn(Math.abs(a - b) + 1e-4f, a + b - 1e-4f)
        val u = Vector3f(target).normalize()
        val v = Vector3f(pole).sub(Vector3f(u).mul(pole.dot(u)))
        if (v.lengthSquared() < 1e-8f) v.set(0f, -1f, 0f)
        v.normalize()
        val cosA = ((a * a + distance * distance - b * b) / (2f * a * distance)).coerceIn(-1f, 1f)
        val angle = acos(cosA)
        val elbow = Vector3f(u).mul(a * cos(angle)).add(Vector3f(v).mul(a * sin(angle)))
        val reach = Vector3f(u).mul(distance)
        val armRotation = Quaternionf().rotationTo(Vector3f(upper).normalize(), Vector3f(elbow).normalize())
        val currentForearm = armRotation.transform(Vector3f(lower).normalize())
        val wantedForearm = Vector3f(reach).sub(elbow).normalize()
        val forearmWorld = Quaternionf().rotationTo(currentForearm, wantedForearm)
        val forearmLocal = Quaternionf(armRotation).conjugate().mul(forearmWorld).mul(armRotation)
        return armRotation to forearmLocal
    }
}

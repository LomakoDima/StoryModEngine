package com.dimalab.storymodengine.client.model.locomotion

import com.dimalab.storymodengine.api.math.Numbers
import com.dimalab.storymodengine.client.model.ModelInstance
import com.dimalab.storymodengine.client.model.PoseModifier
import com.dimalab.storymodengine.client.model.RuntimeNode
import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext
import com.dimalab.storymodengine.client.model.ik.TwoBoneIk
import com.dimalab.storymodengine.common.model.rig.HumanoidRoles
import com.dimalab.storymodengine.common.movement.MantleGeometry
import org.joml.Vector3f

class MantleHands(private val state: LocomotionState) : PoseModifier {

    private class Arm(val upper: RuntimeNode, val lower: RuntimeNode, val effector: Vector3f, val side: Float)

    private var bound = false
    private var arms: List<Arm> = emptyList()

    override fun apply(instance: ModelInstance, context: AnimEvalContext) {
        val entity = state.entity ?: return
        if (context.entity !== entity || !state.enabled || state.mantlePhase < 0f) return
        val edge = MantleClient.edge(entity) ?: return
        if (!bound) bind(instance)
        if (arms.isEmpty()) return
        val weight = window(state.mantlePhase, state.mantleType)
        if (weight <= 0.001f) return
        val forward = MantleGeometry.forward(MantleClient.lockedYaw(entity) ?: entity.yBodyRot)
        val rightX = -forward.z
        val rightZ = forward.x
        val vault = state.mantleType == MantleGeometry.VAULT
        for (arm in arms) {
            if (vault && arm.side > 0f) continue
            val offset = if (vault) 0.0 else HAND_SPREAD * arm.side
            val reach = if (vault) VAULT_REACH else HAND_INSET
            val worldX = edge.x + rightX * offset + forward.x * reach
            val worldZ = edge.z + rightZ * offset + forward.z * reach
            val target = Vector3f(
                (worldX - state.posX).toFloat(),
                (edge.y + HAND_LIFT - state.posY).toFloat(),
                (worldZ - state.posZ).toFloat())
            state.localToModel.transformPosition(target)
            val pole = Vector3f(arm.side, -0.3f, 1f)
            TwoBoneIk.solveChain(arm.upper, arm.lower, arm.effector, target, pole, weight, ARM_SOFTNESS)
        }
    }

    private fun window(phase: Float, type: Int): Float {
        val end = if (type == MantleGeometry.VAULT) 0.6f else 0.75f
        return when {
            phase < START -> Numbers.smootherstep(phase / START)
            phase < end -> 1f
            phase < end + 0.15f -> 1f - Numbers.smootherstep((phase - end) / 0.15f)
            else -> 0f
        }
    }

    private fun bind(instance: ModelInstance) {
        bound = true
        val nodes = instance.nodesByName()
        arms = listOfNotNull(arm(nodes, state.roles.leftArm(), -1f), arm(nodes, state.roles.rightArm(), 1f))
    }

    private fun arm(nodes: Map<String, RuntimeNode>, limb: HumanoidRoles.Limb?, side: Float): Arm? {
        if (limb == null) return null
        val upper = nodes[limb.upper()] ?: return null
        val lower = nodes[limb.lower()] ?: return null
        if (lower.parent() !== upper) return null
        val effector = limb.effectorNode()?.let { nodes[it]?.definition()?.bindTranslation()?.let(::Vector3f) } ?: Vector3f(limb.effector())
        return Arm(upper, lower, effector, side)
    }

    companion object {
        private const val HAND_SPREAD = 0.22
        private const val HAND_LIFT = 0.07
        private const val HAND_INSET = 0.06
        private const val VAULT_REACH = 0.3
        private const val START = 0.12f
        private const val ARM_SOFTNESS = 0.02f
    }
}

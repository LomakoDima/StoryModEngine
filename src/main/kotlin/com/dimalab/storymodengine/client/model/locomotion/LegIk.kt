package com.dimalab.storymodengine.client.model.locomotion

import com.dimalab.storymodengine.api.math.Damping
import com.dimalab.storymodengine.client.model.ModelInstance
import com.dimalab.storymodengine.client.model.PoseModifier
import com.dimalab.storymodengine.client.model.RuntimeNode
import com.dimalab.storymodengine.client.model.animator.BlendSpaceSampler
import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext
import com.dimalab.storymodengine.client.model.ik.TwoBoneIk
import com.dimalab.storymodengine.common.model.rig.HumanoidRoles
import com.dimalab.storymodengine.common.movement.MantleGeometry
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3d
import org.joml.Vector3f
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class LegIk(private val state: LocomotionState) : PoseModifier {

    private class Leg(
        val upper: RuntimeNode,
        val lower: RuntimeNode,
        val effector: Vector3f,
        val index: Int,
        val lockCurve: String,
        val ledgeCurve: String,
        val wallCurve: String,
    ) {
        val groundY = Damping.Spring()
        var grounded = false
        var edgeX = 0f
        var edgeZ = 0f
        var cornerGoal = 0.0
        var near = false
        val lockWeight = Damping.Spring()
        val mantleWeight = Damping.Spring()
        val lock = Vector3d()
        var locked = false
        var broken = false
        val world = Vector3d()
        val target = Vector3f()
        val length = Vector3f(lower.definition().bindTranslation()).length() + effector.length()
        val footHalf = effector.length() / 3f
    }

    private var bound = false
    private var legs: List<Leg> = emptyList()
    private var pelvis: RuntimeNode? = null
    private var spine: RuntimeNode? = null
    private val pelvisY = Damping.Spring()
    private var pelvisReady = false
    private val weight = Damping.Spring()
    private val warpWeight = Damping.Spring()
    private val lastPosition = Vector3d(Double.NaN, 0.0, 0.0)
    private val shift = Vector3f()

    override fun apply(instance: ModelInstance, context: AnimEvalContext) {
        if (!state.ready) return
        val entity = state.entity
        if (entity != null && context.entity !== entity) return
        if (!bound) bind(instance)
        if (legs.isEmpty() || !state.enabled) return
        val dt = context.deltaTime
        val near = state.distanceToCamera < MAX_DISTANCE
        if (teleported()) reset()

        if (state.mantlePhase >= 0f) {
            weight.reset(0f)
            warpWeight.reset(0f)
            pelvisReady = false
            for (leg in legs) {
                leg.locked = false
                leg.grounded = false
                leg.lockWeight.reset(0f)
            }
            if (near) mantle(context, dt)
            return
        }
        for (leg in legs) leg.mantleWeight.reset(0f)

        val suspended = state.suspended
        warpWeight.update(if (!suspended && state.moving && near) 1f else 0f, BLEND_HALF_LIFE, dt)
        if (warpWeight.value > 0.01f) {
            orientationWarp(instance, state.warpAngle * warpWeight.value)
        }

        val wanted = !suspended && near && !state.inAir && state.footIk
        weight.update(if (wanted) 1f else 0f, BLEND_HALF_LIFE, dt)
        if (weight.value < 0.01f) {
            reset()
            return
        }

        val stride = strideScale(context)
        val direction = Math.toRadians(state.direction.toDouble())
        val moveX = sin(direction).toFloat()
        val moveZ = (-cos(direction)).toFloat()
        val footForward = footForward()
        var groundDrop = 0f
        for (leg in legs) {
            val hip = leg.upper.globalMatrix().getTranslation(Vector3f())
            val foot = leg.lower.globalMatrix().transformPosition(Vector3f(leg.effector))
            if (stride != 1f) {
                val along = (foot.x - hip.x) * moveX + (foot.z - hip.z) * moveZ
                foot.add(moveX * along * (stride - 1f), 0f, moveZ * along * (stride - 1f))
            }
            toWorld(foot, leg.world)
            val animatedHeight = (leg.world.y - state.posY).toFloat()
            val clearance = animatedHeight - shinDip(leg) * state.renderScale
            val half = leg.footHalf * state.renderScale
            if (!leg.locked) {
                if (animatedHeight < EDGE_HEIGHT) edgeShift(leg, footForward, half, shift) else shift.set(0f, 0f, 0f)
                leg.edgeX = Damping.decay(leg.edgeX, shift.x, EDGE_HALF_LIFE, dt)
                leg.edgeZ = Damping.decay(leg.edgeZ, shift.z, EDGE_HALF_LIFE, dt)
            }
            leg.world.x += leg.edgeX
            leg.world.z += leg.edgeZ
            val curve = context.curves[leg.lockCurve]
            val planted = if (curve != null) curve > LOCK_THRESHOLD else !state.moving
            updateLock(leg, planted, animatedHeight, dt)
            val sampled = footprint(leg.world.x, leg.world.z, footForward, half)
            val ground = (state.posY + sampled).toFloat()
            if (!leg.grounded) {
                leg.groundY.reset(ground)
                leg.grounded = true
            }
            val groundY = leg.groundY.update(ground, OFFSET_HALF_LIFE, dt)
            val offset = (groundY - state.posY).toFloat()
            leg.world.y += offset
            leg.cornerGoal = groundY + clearance.toDouble()
            leg.near = animatedHeight < LOCK_HEIGHT
            if (leg.near) groundDrop = minOf(groundDrop, offset)
            toModel(leg.world, leg.target)
            publish(leg)
        }

        val pelvisNode = pelvis
        var reachDrop = 0f
        for (leg in legs) {
            if (!leg.near) continue
            val hip = leg.upper.globalMatrix().getTranslation(Vector3f())
            val dx = leg.target.x - hip.x
            val dz = leg.target.z - hip.z
            val reach = leg.length * REACH_FRACTION
            val horizontal = minOf(sqrt(dx * dx + dz * dz), reach)
            val allowed = sqrt(reach * reach - horizontal * horizontal)
            val need = (hip.y - leg.target.y) - allowed
            if (need > 0f) reachDrop = maxOf(reachDrop, need)
        }
        var compressDrop = MAX_PELVIS_DROP
        for (leg in legs) {
            if (!leg.near) continue
            val hip = leg.upper.globalMatrix().getTranslation(Vector3f())
            val dx = leg.target.x - hip.x
            val dz = leg.target.z - hip.z
            val shortest = leg.length * COMPRESSION_FRACTION
            val horizontal = sqrt(dx * dx + dz * dz)
            val vertical = if (horizontal >= shortest) 0f else sqrt(shortest * shortest - horizontal * horizontal)
            compressDrop = maxOf(compressDrop, leg.target.y + vertical - hip.y)
        }
        val wantedDrop = maxOf(MAX_PELVIS_DROP, compressDrop, minOf(groundDrop / state.renderScale, -reachDrop))
            .coerceAtMost(MAX_PELVIS_RISE)
        val wantedPelvis = (state.posY + wantedDrop * state.renderScale).toFloat()
        if (!pelvisReady) {
            pelvisY.reset(wantedPelvis)
            pelvisReady = true
        }
        val pelvisWorld = pelvisY.update(wantedPelvis, PELVIS_HALF_LIFE, dt)
        val pelvisDrop = (((pelvisWorld - state.posY) / state.renderScale).toFloat())
            .coerceIn(MAX_PELVIS_DROP, MAX_PELVIS_RISE) * weight.value
        if (pelvisNode != null && abs(pelvisDrop) > 0.0005f) {
            pelvisNode.translation().y += pelvisDrop
            instance.updateHierarchy()
        }

        val pole = kneePole()
        for (leg in legs) {
            TwoBoneIk.solveChain(leg.upper, leg.lower, leg.effector, leg.target, pole, weight.value, SOFTNESS)
            if (!leg.near) continue
            val sole = Vector3d()
            toWorld(leg.lower.globalMatrix().transformPosition(Vector3f(leg.effector)), sole)
            val corner = sole.y - shinDip(leg) * state.renderScale
            val error = leg.cornerGoal - corner
            if (abs(error) > CORNER_TOLERANCE && abs(error) < MAX_CORNER_FIX) {
                leg.world.y += error
                toModel(leg.world, leg.target)
                TwoBoneIk.solveChain(leg.upper, leg.lower, leg.effector, leg.target, pole, weight.value, SOFTNESS)
            }
        }
    }

    private fun mantle(context: AnimEvalContext, dt: Float) {
        val move = MantleClient.move(state.entityId)
        if (move == null || move.type == MantleGeometry.VAULT || move.startY.isNaN() || move.top.isNaN()) return
        val forward = MantleGeometry.forward(move.yaw)
        val edge = move.edge
        val pole = kneePole()
        for (leg in legs) {
            val planted = context.curves.getOrDefault(leg.lockCurve, 0f) > LOCK_THRESHOLD
            val onWall = context.curves.getOrDefault(leg.wallCurve, 0f) > LOCK_THRESHOLD
            leg.mantleWeight.update(if (planted || onWall) 1f else 0f, LOCK_HALF_LIFE, dt)
            if (leg.mantleWeight.value < 0.01f) continue
            val foot = leg.lower.globalMatrix().transformPosition(Vector3f(leg.effector))
            toWorld(foot, leg.world)
            if (onWall && !planted) {
                if (edge != null) {
                    val past = (leg.world.x - edge.x) * forward.x + (leg.world.z - edge.z) * forward.z
                    leg.world.x -= forward.x * (past + WALL_GAP)
                    leg.world.z -= forward.z * (past + WALL_GAP)
                }
                toModel(leg.world, leg.target)
                publish(leg)
                TwoBoneIk.solveChain(leg.upper, leg.lower, leg.effector, leg.target, pole, leg.mantleWeight.value, SOFTNESS)
                continue
            }
            val onLedge = context.curves.getOrDefault(leg.ledgeCurve, 0f) > LOCK_THRESHOLD
            leg.world.y = (if (onLedge) move.top else move.startY) + shinDip(leg) * state.renderScale
            if (onLedge && edge != null) {
                val past = (leg.world.x - edge.x) * forward.x + (leg.world.z - edge.z) * forward.z
                if (past < EDGE_MARGIN) {
                    leg.world.x += forward.x * (EDGE_MARGIN - past)
                    leg.world.z += forward.z * (EDGE_MARGIN - past)
                }
            }
            toModel(leg.world, leg.target)
            publish(leg)
            TwoBoneIk.solveChain(leg.upper, leg.lower, leg.effector, leg.target, pole, leg.mantleWeight.value, SOFTNESS)
        }
    }

    private fun updateLock(leg: Leg, planted: Boolean, animatedHeight: Float, dt: Float) {
        if (!planted) leg.broken = false
        if (!leg.locked && planted && !leg.broken && animatedHeight < LOCK_HEIGHT) {
            leg.locked = true
            leg.lock.set(leg.world)
        } else if (leg.locked && !planted) {
            leg.locked = false
        } else if (leg.locked && horizontalDistance(leg.lock, leg.world) > LOCK_BREAK) {
            leg.locked = false
            leg.broken = true
        }
        if (leg.locked) leg.lock.y = leg.world.y
        leg.lockWeight.update(if (leg.locked) 1f else 0f, LOCK_HALF_LIFE, dt)
        if (leg.lockWeight.value > 0.001f) {
            val w = leg.lockWeight.value.toDouble().coerceIn(0.0, 1.0)
            leg.world.x += (leg.lock.x - leg.world.x) * w
            leg.world.z += (leg.lock.z - leg.world.z) * w
        }
    }

    private fun publish(leg: Leg) {
        state.footTargets[leg.index].set(leg.world)
        state.footLocks[leg.index].set(leg.lock)
        state.footLocked[leg.index] = leg.locked
    }

    private fun reset() {
        for (leg in legs) {
            leg.locked = false
            leg.broken = false
            leg.lockWeight.reset(0f)
            leg.grounded = false
            leg.edgeX = 0f
            leg.edgeZ = 0f
        }
        pelvisReady = false
    }

    private fun teleported(): Boolean {
        val jumped = !lastPosition.x.isNaN() &&
            (abs(lastPosition.x - state.posX) > TELEPORT || abs(lastPosition.y - state.posY) > TELEPORT || abs(lastPosition.z - state.posZ) > TELEPORT)
        lastPosition.set(state.posX, state.posY, state.posZ)
        return jumped
    }

    private fun bind(instance: ModelInstance) {
        bound = true
        val roles = state.roles
        val nodes = instance.nodesByName()
        pelvis = roles.pelvis()?.let { nodes[it] }
        spine = roles.spine()?.let { nodes[it] }
        legs = listOfNotNull(
            leg(nodes, roles.leftLeg(), 0, "footLockL", "footLedgeL", "footWallL"),
            leg(nodes, roles.rightLeg(), 1, "footLockR", "footLedgeR", "footWallR"))
        if (legs.size != 2) legs = emptyList()
    }

    private fun leg(nodes: Map<String, RuntimeNode>, limb: HumanoidRoles.Limb?, index: Int, lockCurve: String, ledgeCurve: String,
                    wallCurve: String): Leg? {
        if (limb == null) return null
        val upper = nodes[limb.upper()] ?: return null
        val lower = nodes[limb.lower()] ?: return null
        if (lower.parent() !== upper) return null
        val effector = limb.effectorNode()?.let { nodes[it]?.definition()?.bindTranslation()?.let(::Vector3f) } ?: Vector3f(limb.effector())
        return Leg(upper, lower, effector, index, lockCurve, ledgeCurve, wallCurve)
    }

    private fun orientationWarp(instance: ModelInstance, angle: Float) {
        val pelvisNode = pelvis ?: return
        val spineNode = spine
        if (abs(angle) < 0.05f) return
        val before = Matrix4f(pelvisNode.globalMatrix())
        val spineLocal = spineNode?.let { Matrix4f().translationRotateScale(it.translation(), it.rotation(), it.scale()) }
        pelvisNode.rotation().premul(Quaternionf().rotationY(Math.toRadians(-angle.toDouble()).toFloat())).normalize()
        instance.updateHierarchy()
        if (spineNode != null && spineLocal != null && spineNode.parent() === pelvisNode) {
            val corrected = Matrix4f(pelvisNode.globalMatrix()).invert().mul(before).mul(spineLocal)
            corrected.getTranslation(spineNode.translation())
            corrected.getUnnormalizedRotation(spineNode.rotation()).normalize()
            instance.updateHierarchy()
        }
    }

    private fun pelvisForward(): Vector3f =
        pelvis?.globalMatrix()?.getUnnormalizedRotation(Quaternionf())?.normalize()?.transform(Vector3f(0f, 0f, -1f))
            ?: Vector3f(0f, 0f, -1f)

    private fun kneePole(): Vector3f {
        val rotation = pelvis?.globalMatrix()?.getUnnormalizedRotation(Quaternionf())?.normalize() ?: Quaternionf()
        return rotation.transform(Vector3f(0f, KNEE_LIFT, -1f)).normalize()
    }

    private fun footForward(): Vector3f {
        val world = state.modelToLocal.transformDirection(pelvisForward())
        world.y = 0f
        return if (world.lengthSquared() < 1e-6f) Vector3f(0f, 0f, 1f) else world.normalize()
    }

    private fun shinDip(leg: Leg): Float {
        val sole = leg.lower.globalMatrix().transformPosition(Vector3f(leg.effector))
        var lowest = sole.y
        val corner = Vector3f()
        for (cx in floatArrayOf(-leg.footHalf, leg.footHalf)) {
            for (cz in floatArrayOf(-leg.footHalf, leg.footHalf)) {
                corner.set(leg.effector.x + cx, leg.effector.y, leg.effector.z + cz)
                leg.lower.globalMatrix().transformPosition(corner)
                lowest = minOf(lowest, corner.y)
            }
        }
        return sole.y - lowest
    }

    private fun strideScale(context: AnimEvalContext): Float {
        if (!state.moving || state.inAir) return 1f
        val raw = context.curves[BlendSpaceSampler.STRIDE_WARP] ?: return 1f
        return raw.coerceIn(MIN_STRIDE, MAX_STRIDE)
    }

    private fun footprint(x: Double, z: Double, forward: Vector3f, half: Float): Float {
        var best = Float.NaN
        for (step in floatArrayOf(-1f, 0f, 1f)) {
            val height = probe(x + forward.x * half * step, z + forward.z * half * step)
            if (!height.isNaN() && (best.isNaN() || height > best)) best = height
        }
        return if (best.isNaN()) 0f else best
    }

    private fun edgeShift(leg: Leg, forward: Vector3f, half: Float, out: Vector3f) {
        out.set(0f, 0f, 0f)
        val center = probe(leg.world.x, leg.world.z)
        if (center.isNaN()) return
        for (sign in floatArrayOf(1f, -1f)) {
            val tip = probe(leg.world.x + forward.x * half * sign, leg.world.z + forward.z * half * sign)
            if (tip.isNaN() || tip - center < EDGE_RISE) continue
            var inside = 0f
            var outside = half
            repeat(EDGE_STEPS) {
                val mid = (inside + outside) * 0.5f
                val height = probe(leg.world.x + forward.x * mid * sign, leg.world.z + forward.z * mid * sign)
                if (!height.isNaN() && height - center >= EDGE_RISE) outside = mid else inside = mid
            }
            val amount = (half - inside + EDGE_GAP) * sign
            out.set(-forward.x * amount, 0f, -forward.z * amount)
            return
        }
    }

    private fun probe(x: Double, z: Double): Float {
        val sampler = state.ground ?: return Float.NaN
        val hit = sampler.probe(x, z, state.posY + PROBE_UP, state.posY - PROBE_DOWN)
        if (hit.isNaN()) return Float.NaN
        val offset = (hit - state.posY).toFloat()
        if (offset > MAX_STEP) return Float.NaN
        return offset.coerceIn(-MAX_OFFSET, MAX_OFFSET)
    }

    private fun toWorld(model: Vector3f, out: Vector3d) {
        val local = state.modelToLocal.transformPosition(Vector3f(model))
        out.set(state.posX + local.x, state.posY + local.y, state.posZ + local.z)
    }

    private fun toModel(world: Vector3d, out: Vector3f) {
        out.set((world.x - state.posX).toFloat(), (world.y - state.posY).toFloat(), (world.z - state.posZ).toFloat())
        state.localToModel.transformPosition(out)
    }

    private fun horizontalDistance(a: Vector3d, b: Vector3d): Double {
        val dx = a.x - b.x
        val dz = a.z - b.z
        return Math.sqrt(dx * dx + dz * dz)
    }

    companion object {
        private const val MAX_DISTANCE = 32f
        private const val BLEND_HALF_LIFE = 0.06f
        private const val OFFSET_HALF_LIFE = 0.04f
        private const val PELVIS_HALF_LIFE = 0.07f
        private const val LOCK_HALF_LIFE = 0.04f
        private const val LOCK_THRESHOLD = 0.5f
        private const val LOCK_HEIGHT = 0.12f
        private const val LOCK_BREAK = 0.45
        private const val PROBE_UP = 0.6
        private const val PROBE_DOWN = 0.75
        private const val MAX_OFFSET = 0.6f
        private const val MAX_STEP = 0.55f
        private const val MIN_STRIDE = 0.6f
        private const val MAX_STRIDE = 1.6f
        private const val REACH_FRACTION = 0.97f
        private const val COMPRESSION_FRACTION = 0.32f
        private const val MAX_PELVIS_DROP = -0.62f
        private const val MAX_PELVIS_RISE = 0.35f
        private const val CORNER_TOLERANCE = 0.003
        private const val EDGE_RISE = 0.15f
        private const val EDGE_STEPS = 4
        private const val EDGE_GAP = 0.015f
        private const val EDGE_HEIGHT = 0.3f
        private const val EDGE_HALF_LIFE = 0.035f
        private const val MAX_CORNER_FIX = 0.25
        private const val SOFTNESS = 0.035f
        private const val EDGE_MARGIN = 0.08
        private const val WALL_GAP = 0.04
        private const val KNEE_LIFT = 0.4f
        private const val TELEPORT = 3.0
    }
}

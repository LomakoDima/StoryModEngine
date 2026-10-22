package com.dimalab.storymodengine.client.model.locomotion

import com.dimalab.storymodengine.api.math.Damping
import com.dimalab.storymodengine.client.model.ModelInstance
import com.dimalab.storymodengine.client.model.animator.ControllerLayer
import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext
import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.model.rig.HumanoidRoles
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.util.Mth
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.UseAnim
import org.joml.Matrix4f
import org.joml.Vector3d
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class LocomotionState(@JvmField val roles: HumanoidRoles) {

    @JvmField var entity: LivingEntity? = null
    @JvmField var entityId = -1
    @JvmField var ready = false
    @JvmField var suspended = false
    @JvmField var footIk = true
    @JvmField var ground: GroundSampler? = null
    @JvmField var enabled = false
    @JvmField var weight = 0f
    @JvmField var speed = 0f
    @JvmField var direction = 0f
    @JvmField var cardinal = 0f
    @JvmField var cardinalBlend = 0f
    @JvmField var warpAngle = 0f
    @JvmField var moving = false
    @JvmField var hasInput = false
    @JvmField var gait = LocomotionClient.RUN
    @JvmField var rotationMode = LocomotionClient.LOOKING
    @JvmField var stopDistance = 0f
    @JvmField var startDistance = 0f
    @JvmField var pivot = 0f
    @JvmField var leanForward = 0f
    @JvmField var leanSide = 0f
    @JvmField var inAir = false
    @JvmField var verticalSpeed = 0f
    @JvmField var airTime = 0f
    @JvmField var landPhase = 1f
    @JvmField var landStrength = 0f
    @JvmField var turnPhase = -1f
    @JvmField var turnAngle = 0f
    @JvmField var headYaw = 0f
    @JvmField var crouching = false
    @JvmField var mantlePhase = -1f
    @JvmField var mantleType = 0
    @JvmField var mantleHeight = 0f
    @JvmField var renderScale = 1f
    @JvmField var distanceToCamera = 0f
    @JvmField var posX = 0.0
    @JvmField var posY = 0.0
    @JvmField var posZ = 0.0
    @JvmField var velocityXValue = 0f
    @JvmField var velocityZValue = 0f
    @JvmField var stateName = "-"
    @JvmField val footTargets = arrayOf(Vector3d(), Vector3d())
    @JvmField val footLocks = arrayOf(Vector3d(), Vector3d())
    @JvmField val footLocked = BooleanArray(2)
    @JvmField val modelToLocal = Matrix4f()
    @JvmField val localToModel = Matrix4f()

    private val levelGround = LevelGround()
    private val velocityX = Damping.Spring()
    private val velocityZ = Damping.Spring()
    private val cardinalSpring = Damping.Spring()
    private var previousVx = 0f
    private var previousVz = 0f
    private var accelForward = 0f
    private var accelSide = 0f
    private var pivotTimer = 0f
    private var initialized = false
    private var lastLog = 0L

    fun update(instance: ModelInstance, entity: LivingEntity, context: AnimEvalContext, partialTick: Float, dt: Float) {
        this.entity = entity
        entityId = entity.id
        enabled = LocomotionConfig.enabledFor(entity)
        suspended = LocomotionConfig.suspended(entity)
        footIk = LocomotionConfig.footIk(entity)
        levelGround.entity = entity
        ground = levelGround
        updateTransform(entity, partialTick)
        ready = true
        if (dt <= 0f) return

        val rawVx = ((entity.x - entity.xo) * 20.0).toFloat()
        val rawVz = ((entity.z - entity.zo) * 20.0).toFloat()
        if (!initialized || rawVx * rawVx + rawVz * rawVz > TELEPORT_SPEED * TELEPORT_SPEED) {
            velocityX.reset(if (initialized) 0f else rawVx)
            velocityZ.reset(if (initialized) 0f else rawVz)
            previousVx = velocityX.value
            previousVz = velocityZ.value
            initialized = true
        }
        val vx = velocityX.update(rawVx, VELOCITY_HALF_LIFE, dt)
        val vz = velocityZ.update(rawVz, VELOCITY_HALF_LIFE, dt)
        val ax = (vx - previousVx) / dt
        val az = (vz - previousVz) / dt
        previousVx = vx
        previousVz = vz
        speed = sqrt(vx * vx + vz * vz)
        velocityXValue = vx
        velocityZValue = vz

        val bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot)
        val radians = Math.toRadians(bodyYaw.toDouble())
        val forwardX = (-sin(radians)).toFloat()
        val forwardZ = cos(radians).toFloat()
        val rightX = (-cos(radians)).toFloat()
        val rightZ = (-sin(radians)).toFloat()
        context.localForwardSpeed = vx * forwardX + vz * forwardZ
        context.localSideSpeed = vx * rightX + vz * rightZ
        accelForward = Damping.decay(accelForward, ax * forwardX + az * forwardZ, ACCEL_HALF_LIFE, dt)
        accelSide = Damping.decay(accelSide, ax * rightX + az * rightZ, ACCEL_HALF_LIFE, dt)

        val wasMoving = moving
        moving = if (moving) speed > STOP_SPEED else speed > START_SPEED
        if (speed > DIRECTION_SPEED) {
            direction = Damping.wrapDegrees(BodyRotation.velocityYaw(vx, vz) - bodyYaw)
        }
        updateCardinal(dt)

        crouching = entity.isCrouching
        val grounded = entity.onGround() || entity.isPassenger
        val previousVertical = verticalSpeed
        verticalSpeed = ((entity.y - entity.yo) * 20.0).toFloat()
        if (!grounded && !entity.isInWater && !entity.onClimbable()) {
            inAir = true
            airTime += dt
        } else {
            if (inAir && airTime > MIN_AIR_TIME) {
                landPhase = 0f
                landStrength = ((-previousVertical - LIGHT_LANDING) / (HEAVY_LANDING - LIGHT_LANDING)).coerceIn(0f, 1f)
            }
            inAir = false
            airTime = 0f
        }
        landPhase = (landPhase + dt / LAND_DURATION).coerceAtMost(1f)

        hasInput = movementInput(entity, vx, vz, ax, az)
        if (moving && !wasMoving) startDistance = 0f
        if (moving) startDistance += speed * dt
        stopDistance = if (!hasInput && speed > 0.05f) predictedStop(entity) else 0f

        val acceleration = sqrt(ax * ax + az * az)
        if (speed > PIVOT_SPEED && acceleration > PIVOT_ACCEL && (ax * vx + az * vz) < -0.5f * acceleration * speed) {
            pivotTimer = PIVOT_TIME
        }
        pivotTimer = (pivotTimer - dt).coerceAtLeast(0f)
        pivot = if (pivotTimer > 0f) 1f else 0f

        val leanScale = if (moving && !inAir) 1f else 0f
        leanForward = Damping.decay(leanForward, (accelForward / LEAN_ACCEL).coerceIn(-1f, 1f) * leanScale, LEAN_HALF_LIFE, dt)
        leanSide = Damping.decay(leanSide, (accelSide / LEAN_ACCEL).coerceIn(-1f, 1f) * leanScale, LEAN_HALF_LIFE, dt)

        gait = LocomotionClient.gait(entity, speed)
        rotationMode = LocomotionConfig.rotationMode(entity)
        turnPhase = BodyRotation.turnPhase(entity, partialTick)
        turnAngle = BodyRotation.turnAngle(entity)
        headYaw = Damping.wrapDegrees(Mth.rotLerp(partialTick, entity.yHeadRotO, entity.yHeadRot) - bodyYaw).coerceIn(-HEAD_LIMIT, HEAD_LIMIT)
        mantlePhase = MantleClient.phase(entity, partialTick)
        mantleType = MantleClient.type(entity)
        mantleHeight = MantleClient.height(entity)

        weight = Damping.decay(weight, if (driving(entity)) 1f else 0f, WEIGHT_HALF_LIFE, dt)
        stateName = (instance.animator().layer(ALS_LAYER) as? ControllerLayer)?.controller()?.stateId() ?: "-"
        if (LocomotionDebug.enabled) LocomotionDebug.track(entity, this)

        log(entity)
    }

    private fun driving(entity: LivingEntity): Boolean {
        if (!enabled || !entity.isAlive || entity.deathTime > 0 || entity.isSleeping || entity.isPassenger) return false
        if (entity.isUsingItem && !moving) {
            val animation = entity.useItem.useAnimation
            if (animation == UseAnim.EAT || animation == UseAnim.DRINK) return false
        }
        return true
    }

    private fun updateCardinal(dt: Float) {
        if (moving) {
            if (abs(Damping.wrapDegrees(direction - cardinal)) > CARDINAL_HYSTERESIS) {
                cardinal = nearestCardinal(direction)
            }
        } else if (speed < STOP_SPEED) {
            cardinal = 0f
        }
        val target = cardinalBlend + Damping.wrapDegrees(cardinal - cardinalBlend)
        cardinalSpring.value = cardinalBlend
        cardinalBlend = Damping.wrapDegrees(cardinalSpring.update(target, CARDINAL_HALF_LIFE, dt))
        val wanted = if (moving) Damping.wrapDegrees(direction - cardinalBlend).coerceIn(-MAX_WARP, MAX_WARP) else 0f
        warpAngle = Damping.decayAngle(warpAngle, wanted, WARP_HALF_LIFE, dt)
    }

    private fun updateTransform(entity: LivingEntity, partialTick: Float) {
        posX = Mth.lerp(partialTick.toDouble(), entity.xo, entity.x)
        posY = Mth.lerp(partialTick.toDouble(), entity.yo, entity.y)
        posZ = Mth.lerp(partialTick.toDouble(), entity.zo, entity.z)
        renderScale = LocomotionConfig.renderScale(entity)
        val bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot)
        modelToLocal.translation(0f, LocomotionConfig.renderOffsetY(entity), 0f)
            .rotateY(Math.toRadians((180f - bodyYaw).toDouble()).toFloat())
            .scale(renderScale)
        localToModel.set(modelToLocal).invert()
        val camera = Minecraft.getInstance().gameRenderer.mainCamera.position
        distanceToCamera = Math.sqrt(entity.distanceToSqr(camera.x, camera.y, camera.z)).toFloat()
    }

    private fun movementInput(entity: LivingEntity, vx: Float, vz: Float, ax: Float, az: Float): Boolean {
        val local = Minecraft.getInstance().player
        if (entity === local) {
            return local.input.forwardImpulse != 0f || local.input.leftImpulse != 0f
        }
        if (speed < STOP_SPEED) return false
        return (ax * vx + az * vz) / speed > -DECELERATION_INPUT
    }

    private fun predictedStop(entity: LivingEntity): Float {
        val friction = if (entity.onGround()) {
            val level = entity.level()
            val below = BlockPos.containing(entity.x, entity.boundingBox.minY - 0.5000001, entity.z)
            level.getBlockState(below).getFriction(level, below, entity) * 0.91f
        } else {
            0.91f
        }
        if (friction >= 0.999f) return 0f
        return speed / 20f * friction / (1f - friction)
    }

    private fun log(entity: LivingEntity) {
        if (entity !== Minecraft.getInstance().player || !enabled) return
        val now = System.currentTimeMillis()
        if (now - lastLog < 1000L) return
        lastLog = now
        EngineLog.channel("Locomotion").info(
            "[LOCO] state={} speed={} dir={} card={} warp={} gait={} mode={} input={} start={} stop={} pivot={} air={} turn={} mantle={}",
            stateName, fmt(speed), fmt(direction), fmt(cardinal), fmt(warpAngle), gait, rotationMode,
            hasInput, fmt(startDistance), fmt(stopDistance), pivot, inAir, fmt(turnPhase), fmt(mantlePhase))
    }

    private fun fmt(value: Float): String = String.format(java.util.Locale.ROOT, "%.2f", value)

    companion object {
        const val ALS_LAYER = com.dimalab.storymodengine.client.model.animator.AlsHumanoidPreset.LAYER

        private const val VELOCITY_HALF_LIFE = 0.05f
        private const val ACCEL_HALF_LIFE = 0.08f
        private const val TELEPORT_SPEED = 60f
        private const val START_SPEED = 0.6f
        private const val STOP_SPEED = 0.25f
        private const val DIRECTION_SPEED = 0.3f
        private const val CARDINAL_HYSTERESIS = 55f
        private const val CARDINAL_HALF_LIFE = 0.06f
        private const val MAX_WARP = 60f
        private const val WARP_HALF_LIFE = 0.05f
        private const val MIN_AIR_TIME = 0.15f
        private const val LIGHT_LANDING = 6f
        private const val HEAVY_LANDING = 18f
        private const val LAND_DURATION = 0.4f
        private const val DECELERATION_INPUT = 8f
        private const val PIVOT_SPEED = 2.5f
        private const val PIVOT_ACCEL = 25f
        private const val PIVOT_TIME = 0.3f
        private const val LEAN_ACCEL = 30f
        private const val LEAN_HALF_LIFE = 0.15f
        private const val HEAD_LIMIT = 85f
        private const val WEIGHT_HALF_LIFE = 0.06f

        fun nearestCardinal(angle: Float): Float {
            val snapped = Math.round(angle / 90f) * 90f
            return if (snapped <= -180f) 180f else snapped
        }
    }
}

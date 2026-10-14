package com.dimalab.storymodengine.client.vfx.sim

import com.dimalab.storymodengine.client.vfx.definition.DirectionMode
import com.dimalab.storymodengine.client.vfx.definition.EventTrigger
import com.dimalab.storymodengine.client.vfx.definition.ParamKind
import com.dimalab.storymodengine.client.vfx.definition.SimulationSpace
import com.dimalab.storymodengine.client.vfx.ir.CompiledEffect
import com.dimalab.storymodengine.client.vfx.ir.CompiledEmitter
import com.dimalab.storymodengine.client.vfx.ir.EvalContext
import com.dimalab.storymodengine.client.vfx.ir.EventIR
import net.minecraft.client.Minecraft
import com.dimalab.storymodengine.client.model.ModelPoses
import net.minecraft.world.entity.Entity
import org.joml.Vector3d
import java.util.SplittableRandom
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

sealed interface AttachTarget {
    class ToEntity(
        val entityId: Int,
        val offsetX: Float,
        val offsetY: Float,
        val offsetZ: Float,
        val followYaw: Boolean,
        val bone: String? = null,
    ) : AttachTarget

    class ToPoint(val x: Double, val y: Double, val z: Double) : AttachTarget
}

enum class EffectState { PENDING, PLAYING, STOPPING, DEAD }

class EffectInstance(
    val effect: CompiledEffect,
    val seed: Long,
    x: Double,
    y: Double,
    z: Double,
    var attach: AttachTarget?,
    val depth: Int,
) {
    val originX = x
    val originY = y
    val originZ = z
    var cpuOnly = false
    var posX = x
        private set
    var posY = y
        private set
    var posZ = z
        private set
    var prevPosX = x
        private set
    var prevPosY = y
        private set
    var prevPosZ = z
        private set
    var yawRadians = 0f
        private set
    var velX = 0f
        private set
    var velY = 0f
        private set
    var velZ = 0f
        private set

    val params = effect.params.defaults.copyOf()
    val transforms = NodeTransforms(effect.nodes.size)
    val drawsGeometry = effect.nodes.any { it.primitive != null || it.beam != null || it.trail != null || it.model != null || it.screen != null || it.shake != null }
    val nodeTrails = arrayOfNulls<com.dimalab.storymodengine.client.vfx.render.prim.NodeTrail>(effect.nodes.size)
    private val trailPoint = FloatArray(3)
    private val nodeRng = SplittableRandom(seed xor 0x5DEECE66DL)

    val eval = EvalContext(params).also {
        it.seed = ((seed ushr 40) and 0xFFFFFF).toFloat() / 0xFFFFFF
        it.owner = this
    }
    val emitters = effect.emitters.mapIndexed { index, emitter ->
        EmitterInstance(this, emitter, SplittableRandom(seed xor (0x9E3779B97F4A7C15uL.toLong() * (index + 1))))
    }

    var state = EffectState.PLAYING
        private set
    var time = 0f
        private set
    var netId = -1
    var lifetimeLimit = 0f
    var distance = 0f
    var spawnScale = 1f
    var frustumCulled = false
    var missingAttachSteps = 0
    private var quietSteps = 0

    var target: AttachTarget? = null
    var hasTarget = false
        private set
    var targetX = 0.0
        private set
    var targetY = 0.0
        private set
    var targetZ = 0.0
        private set
    var prevTargetX = 0.0
        private set
    var prevTargetY = 0.0
        private set
    var prevTargetZ = 0.0
        private set
    private val boneScratch = Vector3d()

    var boundsMinX = 0f
    var boundsMinY = 0f
    var boundsMinZ = 0f
    var boundsMaxX = 0f
    var boundsMaxY = 0f
    var boundsMaxZ = 0f

    val particleCount: Int get() = emitters.sumOf { it.count }
    val alive: Boolean get() = state != EffectState.DEAD

    fun setParam(name: String, value: Float): Boolean {
        val slot = effect.params.slotOf(name)
        if (slot < 0) return false
        if (effect.params.kindOf(name) == ParamKind.COLOR) return setColor(name, value.toInt())
        params[slot] = value
        return true
    }

    fun setColor(name: String, argb: Int): Boolean {
        val slot = effect.params.slotOf(name)
        if (slot < 0 || effect.params.kindOf(name) != ParamKind.COLOR) return false
        params[slot] = (argb shr 16 and 0xFF) / 255f
        params[slot + 1] = (argb shr 8 and 0xFF) / 255f
        params[slot + 2] = (argb and 0xFF) / 255f
        params[slot + 3] = (argb ushr 24 and 0xFF) / 255f
        return true
    }

    fun param(name: String): Float = effect.params.slotOf(name).let { if (it < 0) 0f else params[it] }

    fun moveTo(x: Double, y: Double, z: Double) {
        attach = null
        posX = x
        posY = y
        posZ = z
    }

    fun stop(immediate: Boolean) {
        if (state == EffectState.DEAD) return
        if (immediate) {
            kill()
            return
        }
        state = EffectState.STOPPING
        emitters.forEach { it.emitting = false }
    }

    fun kill() {
        state = EffectState.DEAD
        emitters.forEach { it.release() }
    }

    fun offsetX(): Float = (posX - originX).toFloat()
    fun offsetY(): Float = (posY - originY).toFloat()
    fun offsetZ(): Float = (posZ - originZ).toFloat()

    internal fun updateTransform(dt: Float) {
        prevPosX = posX
        prevPosY = posY
        prevPosZ = posZ
        updateTarget()
        val attached = attach as? AttachTarget.ToEntity ?: run {
            velX = 0f
            velY = 0f
            velZ = 0f
            return
        }
        val entity: Entity? = Minecraft.getInstance().level?.getEntity(attached.entityId)
        if (entity == null || !entity.isAlive) {
            missingAttachSteps++
            if (missingAttachSteps > MISSING_ATTACH_LIMIT) stop(false)
            return
        }
        missingAttachSteps = 0
        var ox = attached.offsetX
        var oz = attached.offsetZ
        if (attached.followYaw) {
            val facing = (entity as? net.minecraft.world.entity.LivingEntity)?.let { if (attached.bone != null) it.yBodyRot else it.yHeadRot } ?: entity.yRot
            yawRadians = Math.toRadians(-facing.toDouble()).toFloat()
            val c = cos(yawRadians)
            val s = sin(yawRadians)
            val rx = ox * c + oz * s
            val rz = -ox * s + oz * c
            ox = rx
            oz = rz
        }
        if (attached.bone != null && ModelPoses.boneWorld(attached.entityId, attached.bone, boneScratch)) {
            posX = boneScratch.x + ox
            posY = boneScratch.y + attached.offsetY
            posZ = boneScratch.z + oz
        } else {
            posX = entity.x + ox
            posY = entity.y + attached.offsetY
            posZ = entity.z + oz
        }
        if (dt > 0f) {
            velX = ((posX - prevPosX) / dt).toFloat()
            velY = ((posY - prevPosY) / dt).toFloat()
            velZ = ((posZ - prevPosZ) / dt).toFloat()
        }
    }

    private fun updateTarget() {
        val wanted = target
        if (wanted == null) {
            hasTarget = false
            return
        }
        var x: Double
        var y: Double
        var z: Double
        when (wanted) {
            is AttachTarget.ToPoint -> {
                x = wanted.x; y = wanted.y; z = wanted.z
            }
            is AttachTarget.ToEntity -> {
                val entity = Minecraft.getInstance().level?.getEntity(wanted.entityId)
                if (entity == null || !entity.isAlive) {
                    if (!hasTarget) return
                    x = targetX; y = targetY; z = targetZ
                } else if (wanted.bone != null && ModelPoses.boneWorld(wanted.entityId, wanted.bone, boneScratch)) {
                    x = boneScratch.x + wanted.offsetX; y = boneScratch.y + wanted.offsetY; z = boneScratch.z + wanted.offsetZ
                } else {
                    x = entity.x + wanted.offsetX
                    y = entity.y + (if (wanted.offsetY == 0f) entity.bbHeight * 0.6f else wanted.offsetY)
                    z = entity.z + wanted.offsetZ
                }
            }
        }
        if (!hasTarget) {
            prevTargetX = x; prevTargetY = y; prevTargetZ = z
        } else {
            prevTargetX = targetX; prevTargetY = targetY; prevTargetZ = targetZ
        }
        targetX = x; targetY = y; targetZ = z
        hasTarget = true
    }

    internal fun advanceIdle(dt: Float) {
        time += dt
        updateTransform(dt)
        if (effect.emitters.none { it.loop }) kill()
    }

    private val timelineValues = HashMap<String, FloatArray>()

    fun timelineValue(node: String, property: String, channel: Int): Float? =
        timelineValues["$node|$property"]?.getOrNull(channel)

    private fun driveTimeline() {
        val timeline = effect.timeline
        if (timeline.isEmpty) return
        val at = timeline.timeAt(time)
        for (track in timeline.tracks) {
            val values = timelineValues.getOrPut(track.key) { FloatArray(4) }
            for (curve in track.curves) {
                if (curve.channel in values.indices) values[curve.channel] = curve.valueAt(at)
            }
            if (track.node == com.dimalab.storymodengine.client.vfx.definition.VfxNodes.EFFECT &&
                track.property.startsWith("param.")
            ) {
                val slot = effect.params.slotOf(track.property.removePrefix("param."))
                if (slot >= 0 && slot < params.size) params[slot] = values[0]
            }
        }
    }

    private fun recordTrails() {
        for (node in effect.nodes) {
            val def = node.trail ?: continue
            var trail = nodeTrails[node.index]
            if (trail == null) {
                trail = com.dimalab.storymodengine.client.vfx.render.prim.NodeTrail(def.length)
                nodeTrails[node.index] = trail
            }
            transforms.originOf(node.index, trailPoint)
            trail.push(trailPoint[0], trailPoint[1], trailPoint[2], def.every)
        }
    }

    internal fun step(dt: Float, sim: VfxSimulator) {
        if (state == EffectState.DEAD) return
        time += dt
        driveTimeline()
        if (lifetimeLimit > 0f && time >= lifetimeLimit && state == EffectState.PLAYING) stop(false)
        updateTransform(dt)
        if (transforms.size > 0) {
            eval.time = time
            eval.effectTime = time
            eval.emitterProgress = if (lifetimeLimit > 0f) (time / lifetimeLimit).coerceIn(0f, 1f) else 0f
            transforms.evaluate(effect.nodes, eval, nodeRng)
            recordTrails()
        }
        var busy = drawsGeometry && state == EffectState.PLAYING
        for (emitter in emitters) {
            emitter.step(dt, sim)
            if (!emitter.finished) busy = true
        }
        if (!busy) {
            quietSteps++
            if (quietSteps >= 2) kill()
            return
        }
        quietSteps = 0
        updateBounds()
    }

    private fun updateBounds() {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        for (emitter in emitters) {
            if (emitter.gpu != null) {
                if (emitter.count == 0) continue
                val r = maxOf(effect.boundsHint, GPU_BOUNDS)
                if (offsetX() - r < minX) minX = offsetX() - r
                if (offsetY() - r < minY) minY = offsetY() - r
                if (offsetZ() - r < minZ) minZ = offsetZ() - r
                if (offsetX() + r > maxX) maxX = offsetX() + r
                if (offsetY() + r > maxY) maxY = offsetY() + r
                if (offsetZ() + r > maxZ) maxZ = offsetZ() + r
                continue
            }
            val buffer = emitter.buffer ?: continue
            if (buffer.count == 0) continue
            val local = emitter.def.space == SimulationSpace.LOCAL
            val sx = if (local) offsetX() else 0f
            val sy = if (local) offsetY() else 0f
            val sz = if (local) offsetZ() else 0f
            val pad = emitter.def.maxSize
            val xs = buffer.x
            val ys = buffer.y
            val zs = buffer.z
            for (i in 0 until buffer.count) {
                val x = xs[i] + sx
                val y = ys[i] + sy
                val z = zs[i] + sz
                if (x - pad < minX) minX = x - pad
                if (y - pad < minY) minY = y - pad
                if (z - pad < minZ) minZ = z - pad
                if (x + pad > maxX) maxX = x + pad
                if (y + pad > maxY) maxY = y + pad
                if (z + pad > maxZ) maxZ = z + pad
            }
        }
        if (minX > maxX) {
            val r = effect.boundsHint
            minX = offsetX() - r; maxX = offsetX() + r
            minY = offsetY() - r; maxY = offsetY() + r
            minZ = offsetZ() - r; maxZ = offsetZ() + r
        }
        boundsMinX = minX; boundsMinY = minY; boundsMinZ = minZ
        boundsMaxX = maxX; boundsMaxY = maxY; boundsMaxZ = maxZ
    }

    companion object {
        const val MISSING_ATTACH_LIMIT = 90
        const val GPU_BOUNDS = 24f
    }
}

class EmitterInstance(val effect: EffectInstance, val def: CompiledEmitter, val rng: SplittableRandom) {

    var buffer: ParticleBuffer? = null
        private set
    var gpu: com.dimalab.storymodengine.client.vfx.gpu.GpuParticleSystem? = null
        private set
    var backendReason = ""
        private set
    var time = -def.delay
        private set
    var emitting = def.rate != null || def.bursts.isNotEmpty()
    private var spawnAccumulator = 0f
    private val burstsFired = IntArray(def.bursts.size)
    private var cycleStart = 0f
    private var trailCounter = 0
    var trailFresh = false
        private set
    private val position = FloatArray(3)
    private val direction = FloatArray(3)
    private val color = FloatArray(4)
    private val vector = FloatArray(3)

    val count: Int get() = gpu?.aliveEstimate ?: (buffer?.count ?: 0)

    val progress: Float
        get() {
            if (time <= 0f || def.duration <= 0f) return 0f
            val local = if (def.loop) (time - cycleStart) else time
            return (local / def.duration).coerceIn(0f, 1f)
        }

    val finished: Boolean get() = !emitting && count == 0 && time >= 0f

    fun ensureBuffer(): ParticleBuffer = buffer ?: run {
        val system = createGpu()
        gpu = system
        val cpuCapacity = def.max.coerceAtMost(com.dimalab.storymodengine.client.vfx.compile.EffectCompiler.HARD_MAX)
        if (system == null && cpuCapacity < def.max) {
            com.dimalab.storymodengine.common.logging.EngineLog.channel("Vfx").warn(
                "Эмиттер {} на CPU: лимит {} урезан до {} ({})", def.name, def.max, cpuCapacity, backendReason,
            )
        }
        ParticleBufferPool.acquire(system?.stagingCapacity ?: cpuCapacity).also {
            if (system == null && def.trailLength > 1) it.trail = TrailHistory(it.capacity, def.trailLength)
            buffer = it
        }
    }

    private fun createGpu(): com.dimalab.storymodengine.client.vfx.gpu.GpuParticleSystem? {
        if (effect.cpuOnly) {
            backendReason = "превью редактора"
            return null
        }
        val decision = com.dimalab.storymodengine.client.vfx.gpu.GpuEmitterLayout.decide(def)
        backendReason = decision.reason
        val layout = decision.layout ?: return null
        return try {
            com.dimalab.storymodengine.client.vfx.gpu.GpuParticleSystem(this, layout)
        } catch (e: RuntimeException) {
            com.dimalab.storymodengine.client.vfx.gpu.GpuEmitterLayout.markFailed(def, e)
            backendReason = "ошибка GPU: ${e.message}"
            null
        }
    }

    fun gpuFailed(error: RuntimeException) {
        com.dimalab.storymodengine.client.vfx.gpu.GpuEmitterLayout.markFailed(def, error)
        backendReason = "ошибка GPU: ${error.message}"
        dropGpu()
    }

    private fun dropGpu() {
        val system = gpu ?: return
        system.release()
        gpu = null
        buffer?.let {
            it.clear()
            ParticleBufferPool.release(it)
        }
        buffer = null
    }

    fun release() {
        gpu?.release()
        gpu = null
        buffer?.let {
            VfxSimulator.onParticlesRemoved(it.count)
            ParticleBufferPool.release(it)
        }
        buffer = null
        emitting = false
    }

    internal fun step(dt: Float, sim: VfxSimulator) {
        if (time < 0f) {
            time += dt
            if (time < 0f) return
        } else {
            time += dt
        }
        if (gpu != null && !com.dimalab.storymodengine.client.vfx.gpu.GpuVfx.enabledNow()) {
            backendReason = "GPU выключен на лету"
            dropGpu()
        }
        val buf = buffer
        if (gpu == null && buf != null && buf.count > 0) {
            simulate(buf, dt, sim)
        }
        if (emitting) {
            if (effect.state != EffectState.PLAYING) {
                emitting = false
            } else {
                spawnScheduled(dt, sim)
            }
        }
        val system = gpu
        val staging = buffer
        if (system != null && staging != null) {
            effect.eval.emitterProgress = progress
            effect.eval.time = time
            effect.eval.effectTime = effect.time
            try {
                system.step(dt, staging)
            } catch (e: RuntimeException) {
                com.dimalab.storymodengine.client.vfx.gpu.GpuEmitterLayout.markFailed(def, e)
                backendReason = "ошибка GPU: ${e.message}"
                dropGpu()
            }
        }
        if (buffer != null && count == 0 && !emitting) release()
    }

    private fun simulate(buf: ParticleBuffer, dt: Float, sim: VfxSimulator) {
        val n = buf.count
        val x = buf.x; val y = buf.y; val z = buf.z
        val px = buf.px; val py = buf.py; val pz = buf.pz
        val rot = buf.rot; val prot = buf.prot
        val age = buf.age
        for (i in 0 until n) {
            px[i] = x[i]; py[i] = y[i]; pz[i] = z[i]
            prot[i] = rot[i]
            age[i] += dt
        }
        val life = buf.life
        var i = buf.count - 1
        var removed = 0
        while (i >= 0) {
            if (age[i] >= life[i]) {
                if (def.onDeath.isNotEmpty()) queueEvents(def.onDeath, buf, i, sim)
                buf.remove(i)
                removed++
            }
            i--
        }
        if (removed > 0) sim.particlesKilled(removed)
        effect.eval.emitterProgress = progress
        effect.eval.time = time
        effect.eval.effectTime = effect.time
        for (module in def.updateModules) module.update(this, buf, dt)
        val vx = buf.vx; val vy = buf.vy; val vz = buf.vz; val spin = buf.spin
        val speedCurve = def.appearance.speedOverLife
        for (k in 0 until buf.count) {
            val mul = if (speedCurve != null) speedCurve.sample(age[k] / life[k]) * dt else dt
            x[k] += vx[k] * mul
            y[k] += vy[k] * mul
            z[k] += vz[k] * mul
            rot[k] += spin[k] * dt
        }
        for (module in def.postModules) module.update(this, buf, dt)
        val trail = buf.trail
        if (trail != null) {
            trailCounter++
            trailFresh = trailCounter % def.trailEvery == 0
            if (trailFresh) {
                for (k in 0 until buf.count) trail.push(k, x[k], y[k], z[k])
            }
        }
    }

    private fun spawnScheduled(dt: Float, sim: VfxSimulator) {
        effect.eval.emitterProgress = progress
        effect.eval.time = time
        effect.eval.effectTime = effect.time
        var wanted = 0
        val nodeId = com.dimalab.storymodengine.client.vfx.definition.VfxNodes.emitter(def.name)
        if (effect.timelineValue(nodeId, "enabled", 0)?.let { it < 0.5f } == true) return
        val rateOverride = effect.timelineValue("$nodeId/spawn", "rate", 0)
        val rate = def.rate
        if (rateOverride != null) {
            spawnAccumulator += rateOverride.coerceAtLeast(0f) * dt * effect.spawnScale
            val whole = spawnAccumulator.toInt()
            spawnAccumulator -= whole
            wanted += whole
        } else if (rate != null) {
            spawnAccumulator += rate.eval(effect.eval, rng).coerceAtLeast(0f) * dt * effect.spawnScale
            val whole = spawnAccumulator.toInt()
            spawnAccumulator -= whole
            wanted += whole
        }
        val localTime = time - cycleStart
        def.bursts.forEachIndexed { index, burst ->
            while (burstsFired[index] < burst.cycles && localTime >= burst.time + burst.interval * burstsFired[index]) {
                burstsFired[index]++
                wanted += (burst.count.eval(effect.eval, rng) * effect.spawnScale).toInt()
            }
        }
        if (wanted > 0) {
            if (buffer == null) ensureBuffer()
            val system = gpu
            val staging = buffer
            val granted = if (system != null && staging != null) minOf(wanted, system.spawnRoom(staging)) else sim.grant(effect, this, wanted)
            if (granted > 0) spawn(granted, null)
        }
        if (def.duration > 0f && time - cycleStart >= def.duration) {
            if (def.loop) {
                cycleStart += def.duration
                burstsFired.fill(0)
            } else {
                emitting = false
            }
        }
    }

    fun spawn(amount: Int, at: FloatArray?, inheritX: Float = 0f, inheritY: Float = 0f, inheritZ: Float = 0f) {
        val buf = ensureBuffer()
        val count = minOf(amount, buf.free)
        if (count <= 0) return
        val init = def.init
        val eval = effect.eval
        eval.emitterProgress = progress
        eval.time = time
        eval.effectTime = effect.time
        val local = def.space == SimulationSpace.LOCAL
        val baseX = if (local) 0f else effect.offsetX()
        val baseY = if (local) 0f else effect.offsetY()
        val baseZ = if (local) 0f else effect.offsetZ()
        val yaw = effect.yawRadians
        val cy = cos(yaw)
        val sy = sin(yaw)
        val from = buf.count
        for (n in 0 until count) {
            val i = buf.count
            def.shape.sample(rng, eval, position, direction)
            val node = def.nodeIndex
            if (node >= 0 && !effect.transforms.isIdentity(node)) {
                effect.transforms.point(node, position)
                effect.transforms.direction(node, direction)
            }
            val lx = position[0] * cy + position[2] * sy
            val lz = -position[0] * sy + position[2] * cy
            val dx0 = direction[0] * cy + direction[2] * sy
            val dz0 = -direction[0] * sy + direction[2] * cy
            if (at != null) {
                buf.x[i] = at[0] - (if (local) effect.offsetX() else 0f) + lx
                buf.y[i] = at[1] - (if (local) effect.offsetY() else 0f) + position[1]
                buf.z[i] = at[2] - (if (local) effect.offsetZ() else 0f) + lz
            } else {
                buf.x[i] = baseX + lx
                buf.y[i] = baseY + position[1]
                buf.z[i] = baseZ + lz
            }
            var dx: Float
            var dy: Float
            var dz: Float
            when (init.mode) {
                DirectionMode.SHAPE -> { dx = dx0; dy = direction[1]; dz = dz0 }
                DirectionMode.UP -> { dx = 0f; dy = 1f; dz = 0f }
                DirectionMode.VECTOR -> { dx = init.direction[0]; dy = init.direction[1]; dz = init.direction[2] }
                DirectionMode.RANDOM -> {
                    randomUnit(rng, vector)
                    dx = vector[0]; dy = vector[1]; dz = vector[2]
                }
            }
            if (init.coneRadians > 0f) {
                spread(dx, dy, dz, init.coneRadians, rng, vector)
                dx = vector[0]; dy = vector[1]; dz = vector[2]
            }
            val speed = init.speed.eval(eval, rng)
            init.add.eval(eval, rng, vector)
            buf.vx[i] = dx * speed + vector[0] + (effect.velX * init.inherit) + inheritX
            buf.vy[i] = dy * speed + vector[1] + (effect.velY * init.inherit) + inheritY
            buf.vz[i] = dz * speed + vector[2] + (effect.velZ * init.inherit) + inheritZ
            buf.px[i] = buf.x[i]; buf.py[i] = buf.y[i]; buf.pz[i] = buf.z[i]
            val lifetime = init.lifetime.eval(eval, rng).coerceAtLeast(0.02f)
            buf.life[i] = lifetime
            buf.age[i] = 0f
            buf.size[i] = init.size.eval(eval, rng)
            val rotation = Math.toRadians(init.rotationDegrees.eval(eval, rng).toDouble()).toFloat()
            buf.rot[i] = rotation
            buf.prot[i] = rotation
            buf.spin[i] = Math.toRadians(init.angularVelocityDegrees.eval(eval, rng).toDouble()).toFloat()
            init.color.eval(eval, rng, color)
            buf.r[i] = color[0]; buf.g[i] = color[1]; buf.b[i] = color[2]
            buf.a[i] = color[3] * init.alpha.eval(eval, rng)
            buf.seed[i] = rng.nextDouble().toFloat()
            buf.light[i] = 0
            buf.lightAge[i] = -1f
            buf.softAge[i] = -1f
            buf.soft[i] = 1f
            buf.shade[i] = 1f
            buf.nx[i] = 0f
            buf.ny[i] = 1f
            buf.nz[i] = 0f
            buf.flags[i] = 0
            buf.count = i + 1
        }
        if (gpu == null) VfxSimulator.particlesSpawned(count)
        for (module in def.initModules) module.init(this, buf, from, buf.count)
        buf.trail?.let { trail -> for (k in from until buf.count) trail.reset(k, buf.x[k], buf.y[k], buf.z[k]) }
        if (def.onSpawn.isNotEmpty()) {
            for (i in from until buf.count) queueEvents(def.onSpawn, buf, i, VfxSimulator)
        }
    }

    fun collided(buf: ParticleBuffer, i: Int) {
        if (def.onCollide.isNotEmpty()) queueEvents(def.onCollide, buf, i, VfxSimulator)
    }

    private fun queueEvents(events: List<EventIR>, buf: ParticleBuffer, i: Int, sim: VfxSimulator) {
        val local = def.space == SimulationSpace.LOCAL
        val ox = if (local) effect.offsetX() else 0f
        val oy = if (local) effect.offsetY() else 0f
        val oz = if (local) effect.offsetZ() else 0f
        for (event in events) {
            if (event.chance < 1f && rng.nextDouble() > event.chance) continue
            sim.queueEvent(effect, event, buf.x[i] + ox, buf.y[i] + oy, buf.z[i] + oz, buf.vx[i], buf.vy[i], buf.vz[i], rng)
        }
    }

    companion object {
        fun randomUnit(rng: SplittableRandom, out: FloatArray) {
            val u = rng.nextDouble() * 2.0 - 1.0
            val theta = rng.nextDouble() * Math.PI * 2.0
            val s = sqrt(1.0 - u * u)
            out[0] = (s * cos(theta)).toFloat()
            out[1] = u.toFloat()
            out[2] = (s * sin(theta)).toFloat()
        }

        fun spread(dx: Float, dy: Float, dz: Float, angle: Float, rng: SplittableRandom, out: FloatArray) {
            val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
            val nx = dx / len
            val ny = dy / len
            val nz = dz / len
            val cosMax = cos(angle.toDouble())
            val cosT = 1.0 - rng.nextDouble() * (1.0 - cosMax)
            val sinT = sqrt(1.0 - cosT * cosT)
            val phi = rng.nextDouble() * Math.PI * 2.0
            var ax = 0f
            var ay = 1f
            var az = 0f
            if (kotlin.math.abs(ny) > 0.99f) {
                ax = 1f; ay = 0f
            }
            var ux = ay * nz - az * ny
            var uy = az * nx - ax * nz
            var uz = ax * ny - ay * nx
            val ul = sqrt(ux * ux + uy * uy + uz * uz)
            ux /= ul; uy /= ul; uz /= ul
            val vx = ny * uz - nz * uy
            val vy = nz * ux - nx * uz
            val vz = nx * uy - ny * ux
            val c = (sinT * cos(phi)).toFloat()
            val s = (sinT * sin(phi)).toFloat()
            val t = cosT.toFloat()
            out[0] = nx * t + ux * c + vx * s
            out[1] = ny * t + uy * c + vy * s
            out[2] = nz * t + uz * c + vz * s
        }
    }
}

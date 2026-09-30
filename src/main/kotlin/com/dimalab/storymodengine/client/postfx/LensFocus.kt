package com.dimalab.storymodengine.client.postfx

import com.dimalab.storymodengine.common.cinematic.curve.FocusState
import net.minecraft.client.Minecraft
import net.minecraft.world.entity.Entity
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min

object AutoFocus {

    const val MAX_DISTANCE = 256f
    private const val ENTITY_REACH = 64.0
    private const val SNAP_GAP_NANOS = 500_000_000L

    private var current = -1f
    private var lastNanos = 0L

    var measured = 0f
        private set

    fun distance(speed: Float): Float {
        measured = measure()
        val now = System.nanoTime()
        val gap = now - lastNanos
        lastNanos = now
        if (current <= 0f || gap > SNAP_GAP_NANOS) {
            current = measured
            return current
        }
        val dt = (gap / 1_000_000_000.0).toFloat()
        val k = 1f - exp(-dt * speed.coerceAtLeast(0.01f))
        current = exp(ln(current) + (ln(measured) - ln(current)) * k)
        return current
    }

    fun reset() {
        current = -1f
        lastNanos = 0L
    }

    private fun measure(): Float {
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: return MAX_DISTANCE
        val camera = minecraft.gameRenderer.mainCamera
        val from = camera.position
        val look = Vec3(camera.lookVector)
        val hit = level.clip(ClipContext(from, from.add(look.scale(MAX_DISTANCE.toDouble())), ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, null))
        var best = if (hit.type == HitResult.Type.MISS) MAX_DISTANCE.toDouble() else hit.location.distanceTo(from)
        val end = from.add(look.scale(min(best, ENTITY_REACH)))
        val viewer = minecraft.cameraEntity
        val candidates = level.getEntities(null as Entity?, AABB(from, end).inflate(1.0)) {
            it !== viewer && !it.isInvisible && !it.isSpectator
        }
        for (entity in candidates) {
            entity.boundingBox.inflate(0.1).clip(from, end).ifPresent { point -> best = min(best, point.distanceTo(from)) }
        }
        return best.toFloat().coerceIn(0.2f, MAX_DISTANCE)
    }
}

object LensFocus {

    const val EFFECT = "depth_of_field"
    private const val PRIORITY = 1000

    private val owners = LinkedHashMap<String, FocusState>()
    private var installed = false

    fun install() {
        if (installed) return
        installed = true
        PostFxStack.addProducer(Runnable { emit() })
    }

    fun set(owner: String, state: FocusState?) {
        install()
        if (state == null) {
            release(owner)
            return
        }
        if (owners.isEmpty()) PostFxStack.rearmFocusProbe()
        owners.remove(owner)
        owners[owner] = state
        DepthCapture.demand()
    }

    fun release(owner: String) {
        if (owners.remove(owner) != null && owners.isEmpty()) AutoFocus.reset()
    }

    fun active(): FocusState? = owners.values.lastOrNull()

    private fun emit() {
        val focus = active() ?: return
        if (focus.strength <= 0.002f) return
        PostFxStack.request(
            PostFxRequest(
                EFFECT,
                focus.strength,
                mapOf(
                    "focus" to floatArrayOf(focus.distance),
                    "range" to floatArrayOf(focus.range),
                    "auto" to floatArrayOf(if (focus.auto) 1f else 0f),
                ),
                PRIORITY,
                hideHud = false,
            ),
        )
    }
}

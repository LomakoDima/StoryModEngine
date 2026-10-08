package com.dimalab.storymodengine.client.replay

import com.dimalab.storymodengine.client.editor.cutscene.CastBake
import com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin
import com.dimalab.storymodengine.common.replay.TakeActor
import com.dimalab.storymodengine.common.replay.TakeActorKind
import com.dimalab.storymodengine.common.replay.TakeModel
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.minecraft.world.level.ClipContext
import net.minecraft.world.level.Level
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class OperatorStyle(val id: String, val title: String) {
    GAMEPLAY("gameplay", "От лица игрока (как в игре)"),
    BEHIND("behind", "Сзади, через плечо"),
    SIDE("side", "Сбоку"),
    FRONT("front", "Спереди"),
    ORBIT("orbit", "Облёт"),
    STATIC("static", "Неподвижно, следит взглядом");

    companion object {
        fun of(id: String?): OperatorStyle = entries.firstOrNull { it.id == id } ?: BEHIND
    }
}

class CameraShot(
    @JvmField val time: Float,
    @JvmField val x: Double,
    @JvmField val y: Double,
    @JvmField val z: Double,
    @JvmField val yaw: Float,
    @JvmField val pitch: Float,
)

object CameraOperator {

    private const val STEP_TICKS = 4
    private const val SHOULDER = 0.9
    private val ANGLE_OFFSETS = doubleArrayOf(0.0, 25.0, -25.0, 50.0, -50.0, 80.0, -80.0, 120.0, -120.0)
    private val DISTANCE_FACTORS = doubleArrayOf(1.0, 0.8, 0.6, 0.45)

    fun mainActor(model: TakeModel): TakeActor? =
        model.actors.firstOrNull { it.kind == TakeActorKind.PLAYER && it.frames > 0 } ?: model.actors.maxByOrNull { it.frames }

    fun eyeHeight(actor: TakeActor): Double = if (actor.kind == TakeActorKind.PLAYER) 1.5 else 1.0

    fun place(level: Level?, target: Vec3, angleDegrees: Double, distance: Double, height: Double, shoulder: Double): Vec3 {
        var best: Vec3? = null
        var bestScore = Double.MAX_VALUE
        for (offset in ANGLE_OFFSETS) {
            for (factor in DISTANCE_FACTORS) {
                val candidate = offsetPoint(target, angleDegrees + offset, distance * factor, height * (0.7 + 0.3 * factor), shoulder * factor)
                val hit = clip(level, target, candidate)
                val clear = hit == null
                val score = abs(offset) * 0.02 + (1.0 - factor) * 2.0 + if (clear) 0.0 else 100.0 + target.distanceTo(candidate) - target.distanceTo(hit!!)
                if (score < bestScore) {
                    bestScore = score
                    best = if (clear) candidate else pullBack(target, hit!!)
                }
                if (clear) break
            }
            if (bestScore < 1.0) break
        }
        return best ?: offsetPoint(target, angleDegrees, distance, height, shoulder)
    }

    private fun offsetPoint(target: Vec3, angleDegrees: Double, distance: Double, height: Double, shoulder: Double): Vec3 {
        val radians = Math.toRadians(angleDegrees)
        val forwardX = -sin(radians)
        val forwardZ = cos(radians)
        val rightX = -cos(radians)
        val rightZ = -sin(radians)
        return Vec3(target.x + forwardX * distance + rightX * shoulder, target.y + height, target.z + forwardZ * distance + rightZ * shoulder)
    }

    private fun pullBack(target: Vec3, hit: Vec3): Vec3 {
        val direction = hit.subtract(target)
        val length = direction.length()
        if (length < 0.6) return target.add(0.0, 0.4, 0.0)
        return target.add(direction.scale((length - 0.35) / length))
    }

    fun clip(level: Level?, from: Vec3, to: Vec3): Vec3? {
        if (level == null) return null
        val result = level.clip(ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, null))
        return if (result.type == HitResult.Type.MISS) null else result.location
    }

    fun look(from: Vec3, to: Vec3): FloatArray {
        val dx = to.x - from.x
        val dy = to.y - from.y
        val dz = to.z - from.z
        val yaw = Math.toDegrees(atan2(-dx, dz)).toFloat()
        val pitch = Math.toDegrees(-atan2(dy, sqrt(dx * dx + dz * dz))).toFloat()
        return floatArrayOf(yaw, pitch)
    }

    fun generate(
        model: TakeModel,
        actor: TakeActor,
        firstTick: Int,
        lastTick: Int,
        clipStart: Float,
        offsetTick: Int,
        style: OperatorStyle,
        distance: Double,
        height: Double,
        toWorld: (Double, Double, Double) -> Vec3,
        yawOffset: Float,
        level: Level?,
    ): List<CameraShot> {
        val first = maxOf(firstTick, actor.spawnTick)
        val last = minOf(lastTick, actor.endTick - 1, actor.spawnTick + actor.frames - 1)
        if (last < first) return emptyList()
        val eye = eyeHeight(actor)
        val ticks = ArrayList<Int>()
        var t = first
        while (t < last) {
            ticks += t
            t += STEP_TICKS
        }
        ticks += last
        if (style == OperatorStyle.GAMEPLAY) {
            return ticks.map { tick ->
                val eyePoint = smoothedTarget(actor, tick, first, last, eye + 0.12, toWorld, 1)
                CameraShot(clipStart + (tick - offsetTick) / 20f, eyePoint.x, eyePoint.y, eyePoint.z, actor.headYaw(tick) + yawOffset, actor.pitch(tick))
            }
        }
        val targets = ticks.map { tick -> smoothedTarget(actor, tick, first, last, eye, toWorld, 10) }
        val aims = ticks.map { tick -> smoothedTarget(actor, tick, first, last, eye, toWorld, 0) }
        val headings = ticks.map { tick -> smoothedHeading(actor, tick, first, last) + yawOffset }
        val raw = ArrayList<Vec3>(ticks.size)
        var fixed: Vec3? = null
        for (i in ticks.indices) {
            val seconds = (ticks[i] - first) / 20.0
            val angle = when (style) {
                OperatorStyle.BEHIND -> headings[i] + 180.0
                OperatorStyle.SIDE -> headings[i] + 90.0
                OperatorStyle.FRONT -> headings[i].toDouble()
                OperatorStyle.ORBIT -> headings[0] + 180.0 + seconds * 18.0
                OperatorStyle.STATIC, OperatorStyle.GAMEPLAY -> headings[0] + 160.0
            }
            val shoulder = if (style == OperatorStyle.BEHIND) SHOULDER else 0.0
            val position = if (style == OperatorStyle.STATIC) {
                fixed ?: place(level, targets[0], angle, distance * 1.6, height + 0.6, 0.0).also { fixed = it }
            } else {
                place(level, targets[i], angle, distance, height, shoulder)
            }
            raw += position
        }
        val smoothed = if (style == OperatorStyle.STATIC) raw else smooth(raw, targets, level, 3)
        val shots = ArrayList<CameraShot>(ticks.size)
        for (i in ticks.indices) {
            val rotation = look(smoothed[i], aims[i])
            shots += CameraShot(clipStart + (ticks[i] - offsetTick) / 20f, smoothed[i].x, smoothed[i].y, smoothed[i].z, rotation[0], rotation[1])
        }
        return shots
    }

    private fun smoothedTarget(actor: TakeActor, tick: Int, first: Int, last: Int, eye: Double, toWorld: (Double, Double, Double) -> Vec3, radius: Int): Vec3 {
        var x = 0.0
        var y = 0.0
        var z = 0.0
        var count = 0
        for (t in (tick - radius).coerceAtLeast(first)..(tick + radius).coerceAtMost(last)) {
            x += actor.x(t)
            y += actor.y(t)
            z += actor.z(t)
            count++
        }
        return toWorld(x / count, y / count + eye, z / count)
    }

    private fun smoothedHeading(actor: TakeActor, tick: Int, first: Int, last: Int): Float {
        var sx = 0.0
        var sz = 0.0
        for (t in (tick - 20).coerceAtLeast(first)..(tick + 20).coerceAtMost(last)) {
            val radians = Math.toRadians(actor.yaw(t).toDouble())
            sx += -sin(radians)
            sz += cos(radians)
        }
        return Math.toDegrees(atan2(-sx, sz)).toFloat()
    }

    private fun smooth(points: List<Vec3>, targets: List<Vec3>, level: Level?, radius: Int): List<Vec3> {
        val result = ArrayList<Vec3>(points.size)
        for (i in points.indices) {
            var x = 0.0
            var y = 0.0
            var z = 0.0
            var count = 0
            for (j in (i - radius).coerceAtLeast(0)..(i + radius).coerceAtMost(points.size - 1)) {
                x += points[j].x
                y += points[j].y
                z += points[j].z
                count++
            }
            val averaged = Vec3(x / count, y / count, z / count)
            result += if (clip(level, targets[i], averaged) == null) averaged else points[i]
        }
        return result
    }

    fun cameraJson(shots: List<CameraShot>, origin: CutsceneOrigin, existingFov: JsonArray?): JsonObject {
        val radians = Math.toRadians(-origin.yaw().toDouble())
        val c = cos(radians)
        val s = sin(radians)
        val count = shots.size
        val times = FloatArray(count)
        val xs = FloatArray(count)
        val ys = FloatArray(count)
        val zs = FloatArray(count)
        val yaws = FloatArray(count)
        val pitches = FloatArray(count)
        for ((i, shot) in shots.withIndex()) {
            val dx = shot.x - origin.x()
            val dz = shot.z - origin.z()
            times[i] = shot.time
            xs[i] = (dx * c - dz * s).toFloat()
            ys[i] = (shot.y - origin.y()).toFloat()
            zs[i] = (dx * s + dz * c).toFloat()
            yaws[i] = shot.yaw - origin.yaw()
            pitches[i] = shot.pitch
        }
        CastBake.unwrap(yaws)
        val camera = JsonObject()
        val translation = JsonObject()
        translation.add("x", keys(times, xs, 0.06f))
        translation.add("y", keys(times, ys, 0.06f))
        translation.add("z", keys(times, zs, 0.06f))
        camera.add("translation", translation)
        val rotation = JsonObject()
        rotation.add("pitch", keys(times, pitches, 1.2f))
        rotation.add("yaw", keys(times, yaws, 1.2f))
        camera.add("rotation", rotation)
        camera.add("fov", existingFov?.deepCopy() ?: JsonArray().also { array ->
            val key = JsonObject()
            key.addProperty("t", times.firstOrNull() ?: 0f)
            key.addProperty("v", 65f)
            array.add(key)
        })
        return camera
    }

    private fun keys(times: FloatArray, values: FloatArray, tolerance: Float): JsonArray {
        val array = JsonArray()
        for (index in CastBake.simplify(times, values, tolerance)) {
            val key = JsonObject()
            key.addProperty("t", Math.round(times[index] * 1000f) / 1000f)
            key.addProperty("v", Math.round(values[index] * 10000f) / 10000f)
            array.add(key)
        }
        return array
    }
}

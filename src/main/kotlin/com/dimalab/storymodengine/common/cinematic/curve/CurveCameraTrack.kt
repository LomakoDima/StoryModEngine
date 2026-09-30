package com.dimalab.storymodengine.common.cinematic.curve

import com.dimalab.storymodengine.api.math.Angles
import com.dimalab.storymodengine.common.cinematic.binding.LookAt
import com.dimalab.storymodengine.common.cinematic.state.CameraState
import com.dimalab.storymodengine.common.cinematic.track.CameraSource
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import org.joml.Vector3f

class CurveCameraTrack(
    @JvmField val x: CurveChannel,
    @JvmField val y: CurveChannel,
    @JvmField val z: CurveChannel,
    @JvmField val pitch: CurveChannel,
    @JvmField val yaw: CurveChannel,
    @JvmField val roll: CurveChannel,
    @JvmField val fov: CurveChannel,
    private val target: LookAt?,
) : CameraSource {

    override fun evaluate(tick: Int, partialTick: Float): CameraState = at((tick + partialTick) / TICKS_PER_SECOND)

    fun at(seconds: Float): CameraState = CameraState(
        Vector3f(x.sample(seconds, 0f), y.sample(seconds, 0f), z.sample(seconds, 0f)),
        Angles.fromYawPitch(yaw.sample(seconds, 0f), pitch.sample(seconds, 0f)),
        fov.sample(seconds, DEFAULT_FOV),
        roll.sample(seconds, 0f),
    )

    override fun lookAt(): LookAt? = target

    companion object {
        const val TICKS_PER_SECOND = 20f
        const val DEFAULT_FOV = 70f
    }
}

object CurveJson {

    @JvmStatic
    fun channel(element: JsonElement?, discrete: Boolean): CurveChannel {
        val array = element?.takeIf { it.isJsonArray }?.asJsonArray ?: return CurveChannel(emptyList(), discrete)
        val keys = ArrayList<CurveKey>(array.size())
        for (item in array) {
            val key = item.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val incoming = pair(key, "in")
            val outgoing = pair(key, "out")
            keys += CurveKey(
                number(key, "t"),
                number(key, "v"),
                if (discrete) CurveInterp.CONSTANT else CurveInterp.of(string(key, "i")),
                CurveHandles.of(string(key, "h")),
                incoming[0], incoming[1], outgoing[0], outgoing[1],
            )
        }
        return CurveChannel(keys, discrete)
    }

    @JvmStatic
    fun channel(owner: JsonObject?, name: String): CurveChannel = channel(owner?.get(name), false)

    @JvmStatic
    fun write(channel: CurveChannel): JsonArray {
        val array = JsonArray()
        for (key in channel.keys) {
            val json = JsonObject()
            json.addProperty("t", key.time)
            json.addProperty("v", key.value)
            if (key.interp != CurveInterp.BEZIER) json.addProperty("i", key.interp.id)
            if (key.handles != CurveHandles.AUTO) {
                json.addProperty("h", key.handles.id)
                json.add("in", JsonArray().also { it.add(key.inTime); it.add(key.inValue) })
                json.add("out", JsonArray().also { it.add(key.outTime); it.add(key.outValue) })
            }
            array.add(json)
        }
        return array
    }

    private fun number(owner: JsonObject, key: String): Float =
        owner.get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asFloat ?: 0f

    private fun string(owner: JsonObject, key: String): String? =
        owner.get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun pair(owner: JsonObject, key: String): FloatArray {
        val array = owner.get(key)?.takeIf { it.isJsonArray }?.asJsonArray ?: return floatArrayOf(0f, 0f)
        return floatArrayOf(
            array.getOrNull(0)?.takeIf { it.isJsonPrimitive }?.asFloat ?: 0f,
            array.getOrNull(1)?.takeIf { it.isJsonPrimitive }?.asFloat ?: 0f,
        )
    }

    private fun JsonArray.getOrNull(index: Int): JsonElement? = if (index in 0 until size()) get(index) else null
}

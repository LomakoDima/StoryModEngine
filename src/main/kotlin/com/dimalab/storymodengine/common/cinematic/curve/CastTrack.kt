package com.dimalab.storymodengine.common.cinematic.curve

import com.dimalab.storymodengine.common.replay.TakeProfile
import com.google.gson.JsonArray
import com.google.gson.JsonObject

class CastSource(
    @JvmField val kind: String,
    @JvmField val entity: String,
    @JvmField val nbt: String,
    @JvmField val profile: TakeProfile?,
    @JvmField val npcModel: String?,
    @JvmField val npcSkin: String?,
    @JvmField val npcAnimation: String?,
) {
    companion object {
        const val PLAYER = "player"
        const val ENTITY = "entity"
        const val NPC = "npc"
        const val NPC_TYPE = "storymodengine:npc"

        fun parse(json: JsonObject?): CastSource {
            if (json == null) return CastSource(ENTITY, "minecraft:armor_stand", "{}", null, null, null, null)
            val kind = string(json, "kind") ?: ENTITY
            val profile = json.get("profile")?.takeIf { it.isJsonObject }?.asJsonObject?.let { p ->
                TakeProfile(string(p, "id") ?: "", string(p, "name") ?: "Player", string(p, "textures"), string(p, "signature"))
            }
            val npc = json.get("npc")?.takeIf { it.isJsonObject }?.asJsonObject
            return CastSource(
                kind,
                when (kind) {
                    PLAYER -> "minecraft:player"
                    NPC -> NPC_TYPE
                    else -> string(json, "entity") ?: "minecraft:armor_stand"
                },
                string(json, "nbt") ?: "{}",
                profile,
                npc?.let { string(it, "model") },
                npc?.let { string(it, "skin") },
                npc?.let { string(it, "animation") },
            )
        }
    }
}

class CastTakeLink(
    @JvmField val take: String,
    @JvmField val actor: Int,
    @JvmField val startTick: Int,
    @JvmField val offsetTicks: Int,
) {
    fun takeTick(tick: Int): Int = offsetTicks + (tick - startTick).coerceAtLeast(0)

    fun cutsceneTick(takeTick: Int): Int = startTick + (takeTick - offsetTicks)
}

class CastActor(
    @JvmField val name: String,
    @JvmField val source: CastSource,
    @JvmField val link: CastTakeLink?,
    @JvmField val x: CurveChannel,
    @JvmField val y: CurveChannel,
    @JvmField val z: CurveChannel,
    @JvmField val yaw: CurveChannel,
    @JvmField val pitch: CurveChannel,
    @JvmField val headYaw: CurveChannel,
    @JvmField val spawnTick: Int,
    @JvmField val endTick: Int,
) {
    fun alive(tick: Int): Boolean = tick >= spawnTick && tick < endTick

    fun pose(seconds: Float, out: FloatArray) {
        out[0] = x.sample(seconds, 0f)
        out[1] = y.sample(seconds, 0f)
        out[2] = z.sample(seconds, 0f)
        out[3] = yaw.sample(seconds, 0f)
        out[4] = pitch.sample(seconds, 0f)
        out[5] = if (headYaw.isEmpty) out[3] else headYaw.sample(seconds, out[3])
    }

    companion object {
        const val TICKS_PER_SECOND = 20f

        @JvmStatic
        fun isCast(json: JsonObject): Boolean = json.has("source")

        @JvmStatic
        fun parse(json: JsonObject, index: Int): CastActor {
            val curves = json.get("curves")?.takeIf { it.isJsonObject }?.asJsonObject
            val link = json.get("take")?.takeIf { it.isJsonObject }?.asJsonObject?.let { t ->
                val take = string(t, "take")
                if (take.isNullOrBlank()) null else CastTakeLink(
                    take,
                    number(t, "actor", 0f).toInt(),
                    Math.round(number(t, "start", 0f) * TICKS_PER_SECOND),
                    Math.round(number(t, "offset", 0f) * TICKS_PER_SECOND),
                )
            }
            val spawn = Math.round(number(json, "spawn", 0f) * TICKS_PER_SECOND)
            val end = if (json.has("end")) Math.round(number(json, "end", 0f) * TICKS_PER_SECOND) else Int.MAX_VALUE / 2
            return CastActor(
                string(json, "name") ?: "actor${index + 1}",
                CastSource.parse(json.get("source")?.takeIf { it.isJsonObject }?.asJsonObject),
                link,
                CurveJson.channel(curves, "x"),
                CurveJson.channel(curves, "y"),
                CurveJson.channel(curves, "z"),
                CurveJson.channel(curves, "yaw"),
                CurveJson.channel(curves, "pitch"),
                CurveJson.channel(curves, "headYaw"),
                spawn,
                end.coerceAtLeast(spawn + 1),
            )
        }
    }
}

class CastTrack(@JvmField val actors: List<CastActor>) {

    val isEmpty: Boolean get() = actors.isEmpty()

    companion object {
        @JvmField
        val EMPTY = CastTrack(emptyList())

        @JvmStatic
        fun parse(array: JsonArray?): CastTrack {
            if (array == null) return EMPTY
            val actors = ArrayList<CastActor>()
            for ((index, element) in array.withIndex()) {
                val json = element.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                if (CastActor.isCast(json)) actors += CastActor.parse(json, index)
            }
            return if (actors.isEmpty()) EMPTY else CastTrack(actors)
        }
    }
}

private fun string(owner: JsonObject, key: String): String? =
    owner.get(key)?.takeIf { it.isJsonPrimitive }?.asString

private fun number(owner: JsonObject, key: String, fallback: Float): Float =
    owner.get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asFloat ?: fallback

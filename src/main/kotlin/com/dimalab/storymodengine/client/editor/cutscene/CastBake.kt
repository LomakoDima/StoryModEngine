package com.dimalab.storymodengine.client.editor.cutscene

import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.client.replay.TakeLibrary
import com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin
import com.dimalab.storymodengine.common.replay.TakeActor
import com.dimalab.storymodengine.common.replay.TakeActorKind
import com.dimalab.storymodengine.common.replay.TakeModel
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.minecraft.client.Minecraft
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

object CastBake {

    const val POSITION_TOLERANCE = 0.02f
    const val ANGLE_TOLERANCE = 1f
    private const val TICKS = 20f

    fun bake(session: CutsceneSession, clipId: String, actorId: Int) {
        val clip = CutsceneClips.element(session.document.root, clipId) ?: return
        val takeRef = CutsceneJson.string(clip, "take", "")
        val take = TakeLibrary.parse(takeRef) ?: return
        TakeLibrary.load(take).whenComplete { model, error ->
            Minecraft.getInstance().execute {
                if (error != null || model == null) {
                    EditorNotifications.error("Запись не читается", (error?.cause ?: error)?.message ?: take.toString())
                    return@execute
                }
                val currentClip = CutsceneClips.element(session.document.root, clipId) ?: return@execute
                val root = session.document.root
                val actor = bakeJson(model, currentClip, actorId, CutsceneJson.origin(root), takeRef, existingNames(root))
                if (actor == null) {
                    EditorNotifications.error("Нечего запекать", "Актёр не попадает в диапазон клипа")
                    return@execute
                }
                actors(root).add(actor)
                val excluded = TakeClipJson.excluded(currentClip) + actorId
                currentClip.add("excluded", TakeClipJson.excludedJson(excluded))
                session.document.edited()
                EditorNotifications.success("Запечено", "«${CutsceneJson.string(actor, "name", "")}»: ключи в группе актёра")
            }
        }
    }

    fun unbake(session: CutsceneSession, takeRef: String, actorId: Int) {
        val root = session.document.root
        val actors = actors(root)
        var removed = false
        for (i in actors.size() - 1 downTo 0) {
            val json = actors.get(i).takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val link = json.get("take")?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            if (CutsceneJson.string(link, "take", "") == takeRef && CutsceneJson.number(link, "actor", -1f).toInt() == actorId) {
                actors.remove(i)
                removed = true
            }
        }
        for (clip in CutsceneClips.existing(root, ClipKind.TAKES)) {
            val json = clip.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            if (CutsceneJson.string(json, "take", "") != takeRef) continue
            json.add("excluded", TakeClipJson.excludedJson(TakeClipJson.excluded(json) - actorId))
        }
        if (removed) session.document.edited()
    }

    fun bakedActor(root: JsonObject, takeRef: String, actorId: Int): Boolean =
        castActors(root).any { (_, json) ->
            val link = json.get("take")?.takeIf { it.isJsonObject }?.asJsonObject
            link != null && CutsceneJson.string(link, "take", "") == takeRef && CutsceneJson.number(link, "actor", -1f).toInt() == actorId
        }

    fun castActors(root: JsonObject): List<Pair<Int, JsonObject>> {
        val array = root.get("actors")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return array.mapIndexedNotNull { index, element ->
            val json = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapIndexedNotNull null
            if (json.has("source")) index to json else null
        }
    }

    fun actors(root: JsonObject): JsonArray {
        val existing = root.get("actors")?.takeIf { it.isJsonArray }?.asJsonArray
        if (existing != null) return existing
        val created = JsonArray()
        root.add("actors", created)
        return created
    }

    private fun existingNames(root: JsonObject): Set<String> =
        castActors(root).map { CutsceneJson.string(it.second, "name", "") }.toSet()

    fun bakeJson(
        model: TakeModel,
        clip: JsonObject,
        actorId: Int,
        origin: CutsceneOrigin,
        takeRef: String,
        names: Set<String>,
    ): JsonObject? {
        val actor = model.actor(actorId) ?: return null
        val start = CutsceneJson.number(clip, "start", 0f)
        val duration = CutsceneJson.number(clip, "duration", 1f)
        val offset = CutsceneJson.number(clip, "offset", 0f)
        val startTick = Math.round(start * TICKS)
        val offsetTick = Math.round(offset * TICKS)
        val durationTicks = Math.round(duration * TICKS).coerceAtLeast(1)
        val first = maxOf(offsetTick, actor.spawnTick)
        val last = minOf(offsetTick + durationTicks, actor.endTick, actor.spawnTick + actor.frames) - 1
        if (last < first) return null
        val pivot = clip.get("pivot")?.takeIf { it.isJsonObject }?.asJsonObject
        val followOrigin = CutsceneJson.string(clip, "placement", "world") == "origin" && pivot != null
        val baseX = if (followOrigin) CutsceneJson.number(pivot!!, "x", 0f).toDouble() else origin.x().toDouble()
        val baseY = if (followOrigin) CutsceneJson.number(pivot!!, "y", 0f).toDouble() else origin.y().toDouble()
        val baseZ = if (followOrigin) CutsceneJson.number(pivot!!, "z", 0f).toDouble() else origin.z().toDouble()
        val baseYaw = if (followOrigin) CutsceneJson.number(pivot!!, "yaw", 0f) else origin.yaw()
        val radians = Math.toRadians(-baseYaw.toDouble())
        val c = cos(radians)
        val s = sin(radians)
        val count = last - first + 1
        val times = FloatArray(count)
        val xs = FloatArray(count)
        val ys = FloatArray(count)
        val zs = FloatArray(count)
        val yaws = FloatArray(count)
        val pitches = FloatArray(count)
        val heads = FloatArray(count)
        for (i in 0 until count) {
            val tick = first + i
            times[i] = start + (tick - offsetTick) / TICKS
            val dx = actor.x(tick) - baseX
            val dz = actor.z(tick) - baseZ
            xs[i] = (dx * c - dz * s).toFloat()
            ys[i] = (actor.y(tick) - baseY).toFloat()
            zs[i] = (dx * s + dz * c).toFloat()
            yaws[i] = actor.yaw(tick) - baseYaw
            pitches[i] = actor.pitch(tick)
            heads[i] = actor.headYaw(tick) - baseYaw
        }
        unwrap(yaws)
        unwrap(heads)
        val curves = JsonObject()
        val axis = POSITION_TOLERANCE / Math.sqrt(3.0).toFloat()
        curves.add("x", keys(times, xs, axis))
        curves.add("y", keys(times, ys, axis))
        curves.add("z", keys(times, zs, axis))
        curves.add("yaw", keys(times, yaws, ANGLE_TOLERANCE))
        curves.add("pitch", keys(times, pitches, ANGLE_TOLERANCE))
        curves.add("headYaw", keys(times, heads, ANGLE_TOLERANCE))
        val json = JsonObject()
        json.addProperty("name", uniqueName(actor.label, names))
        json.add("source", source(actor))
        val link = JsonObject()
        link.addProperty("take", takeRef)
        link.addProperty("actor", actor.id)
        link.addProperty("start", start)
        link.addProperty("offset", offset)
        json.add("take", link)
        json.addProperty("spawn", CutsceneSession.round(times.first(), 1000f))
        json.addProperty("end", CutsceneSession.round(times.last() + 1f / TICKS, 1000f))
        json.add("curves", curves)
        return json
    }

    private fun source(actor: TakeActor): JsonObject {
        val json = JsonObject()
        if (actor.kind == TakeActorKind.PLAYER) {
            json.addProperty("kind", "player")
            actor.profile?.let { profile ->
                val p = JsonObject()
                p.addProperty("id", profile.id)
                p.addProperty("name", profile.name)
                profile.textures?.let { p.addProperty("textures", it) }
                profile.signature?.let { p.addProperty("signature", it) }
                json.add("profile", p)
            }
        } else {
            json.addProperty("kind", "entity")
            json.addProperty("entity", actor.type)
            json.addProperty("nbt", actor.nbt)
        }
        return json
    }

    private fun uniqueName(base: String, names: Set<String>): String {
        val clean = base.ifBlank { "actor" }
        if (clean !in names) return clean
        var index = 2
        while ("${clean}_$index" in names) index++
        return "${clean}_$index"
    }

    fun unwrap(values: FloatArray) {
        for (i in 1 until values.size) {
            var v = values[i]
            val previous = values[i - 1]
            while (v - previous > 180f) v -= 360f
            while (v - previous < -180f) v += 360f
            values[i] = v
        }
    }

    private fun keys(times: FloatArray, values: FloatArray, tolerance: Float): JsonArray {
        val array = JsonArray()
        for (index in simplify(times, values, tolerance)) {
            val key = JsonObject()
            key.addProperty("t", CutsceneSession.round(times[index], 1000f))
            key.addProperty("v", CutsceneSession.round(values[index], 10000f))
            key.addProperty("i", "linear")
            array.add(key)
        }
        return array
    }

    fun simplify(times: FloatArray, values: FloatArray, tolerance: Float): IntArray {
        val count = values.size
        if (count <= 2) return IntArray(count) { it }
        val keep = BooleanArray(count)
        keep[0] = true
        keep[count - 1] = true
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to count - 1)
        while (stack.isNotEmpty()) {
            val (a, b) = stack.removeLast()
            if (b - a < 2) continue
            val ta = times[a]
            val tb = times[b]
            val va = values[a]
            val vb = values[b]
            var worst = -1f
            var worstIndex = -1
            for (i in a + 1 until b) {
                val f = if (tb - ta <= 1e-6f) 0f else (times[i] - ta) / (tb - ta)
                val error = abs(values[i] - (va + (vb - va) * f))
                if (error > worst) {
                    worst = error
                    worstIndex = i
                }
            }
            if (worst > tolerance && worstIndex > 0) {
                keep[worstIndex] = true
                stack.addLast(a to worstIndex)
                stack.addLast(worstIndex to b)
            }
        }
        var flat = true
        for (i in 1 until count) if (abs(values[i] - values[0]) > tolerance) flat = false
        if (flat) return intArrayOf(0)
        return (0 until count).filter { keep[it] }.toIntArray()
    }
}

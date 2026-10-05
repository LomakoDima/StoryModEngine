package com.dimalab.storymodengine.client.editor.cutscene

import com.dimalab.storymodengine.client.ui.timeline.ClipLane
import com.dimalab.storymodengine.client.ui.timeline.TrackClip
import com.dimalab.storymodengine.client.ui.timeline.TrackGroup
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import java.util.Locale

enum class ClipKind(
    val id: String,
    val array: String,
    val title: String,
    val icon: String,
    val color: Int,
    val instant: Boolean,
) {
    SUBTITLES("subtitles", "subtitles", "Субтитры", "dialogue", 0xFF4F8FCF.toInt(), false),
    SOUNDS("sounds", "sounds", "Звук", "sound", 0xFF6BB86B.toInt(), true),
    FADES("fades", "fades", "Затемнения", "light", 0xFF8A8A8A.toInt(), false),
    VFX("vfx", "vfx", "VFX", "vfx", 0xFFE08F3A.toInt(), true),
    POSTFX("postfx", "postfx", "Эффекты экрана", "shader", 0xFFB06BD6.toInt(), false),
    VIDEOS("videos", "videos", "Видео", "video", 0xFF4FB0C6.toInt(), false),
    TAKES("takes", "takes", "Записи", "replay", 0xFFD0705A.toInt(), false),
    MARKERS("markers", "markers", "Маркеры", "waypoint", 0xFFE0D06B.toInt(), true);

    companion object {
        fun of(id: String): ClipKind? = entries.firstOrNull { it.id == id }
    }
}

object CutsceneClips {

    const val GROUP = "clips"
    private const val BROKEN_COLOR = 0xFFE05252.toInt()

    fun clipId(kind: ClipKind, index: Int) = "${kind.id}:$index"

    fun parse(id: String): Pair<ClipKind, Int>? {
        val kind = ClipKind.of(id.substringBefore(':')) ?: return null
        val index = id.substringAfter(':').toIntOrNull() ?: return null
        return kind to index
    }

    fun group(root: JsonObject, collapsed: Boolean): TrackGroup {
        val group = TrackGroup(GROUP, "Клипы", 0xFFB0B8C8.toInt())
        group.structural = true
        group.listed = true
        group.collapsed = collapsed
        var total = 0
        for (kind in ClipKind.entries) {
            val lane = ClipLane(kind.id, kind.title, kind.icon, kind.color, kind.instant)
            for ((index, element) in existing(root, kind).withIndex()) {
                val json = element.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val broken = CutsceneDependencies.clipBroken(kind, json)
                lane.clips += TrackClip(
                    clipId(kind, index), start(kind, json), duration(kind, json),
                    if (broken) "⚠ ${label(kind, json)}" else label(kind, json),
                    if (broken) BROKEN_COLOR else kind.color,
                )
                total++
            }
            group.lanes += lane
        }
        group.caption = "$total клип(ов)"
        return group
    }

    fun element(root: JsonObject, id: String): JsonObject? {
        val (kind, index) = parse(id) ?: return null
        return existing(root, kind).let { if (index in 0 until it.size()) it.get(index).takeIf { e -> e.isJsonObject }?.asJsonObject else null }
    }

    fun write(root: JsonObject, clip: TrackClip) {
        val (kind, _) = parse(clip.id) ?: return
        val json = element(root, clip.id) ?: return
        if (kind.instant) {
            json.addProperty("tick", CutsceneSession.round(clip.start, 1000f))
        } else {
            json.addProperty("start", CutsceneSession.round(clip.start, 1000f))
            json.addProperty("duration", CutsceneSession.round(clip.duration, 1000f))
        }
    }

    fun add(root: JsonObject, kind: ClipKind, time: Float): String {
        val list = array(root, kind)
        val json = template(kind, time, list.size())
        list.add(json)
        return clipId(kind, list.size() - 1)
    }

    fun remove(root: JsonObject, id: String) {
        val (kind, index) = parse(id) ?: return
        val list = array(root, kind)
        if (index in 0 until list.size()) list.remove(index)
    }

    fun duplicate(root: JsonObject, id: String): String? {
        val (kind, _) = parse(id) ?: return null
        val source = element(root, id) ?: return null
        val copy = source.deepCopy()
        if (kind.instant) {
            copy.addProperty("tick", CutsceneSession.round(CutsceneJson.number(copy, "tick", 0f) + 0.5f, 1000f))
        } else {
            val shift = CutsceneJson.number(copy, "duration", 1f)
            copy.addProperty("start", CutsceneSession.round(CutsceneJson.number(copy, "start", 0f) + shift, 1000f))
        }
        if (kind == ClipKind.MARKERS) copy.addProperty("name", CutsceneJson.string(copy, "name", "marker") + "_copy")
        val list = array(root, kind)
        list.add(copy)
        return clipId(kind, list.size() - 1)
    }

    fun existing(root: JsonObject, kind: ClipKind): JsonArray =
        root.get(kind.array)?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray()

    fun array(root: JsonObject, kind: ClipKind): JsonArray {
        val existing = root.get(kind.array)?.takeIf { it.isJsonArray }?.asJsonArray
        if (existing != null) return existing
        val created = JsonArray()
        root.add(kind.array, created)
        return created
    }

    private fun start(kind: ClipKind, json: JsonObject): Float =
        CutsceneJson.number(json, if (kind.instant) "tick" else "start", 0f)

    private fun duration(kind: ClipKind, json: JsonObject): Float =
        if (kind.instant) 0f else CutsceneJson.number(json, "duration", 1f)

    fun label(kind: ClipKind, json: JsonObject): String = when (kind) {
        ClipKind.SUBTITLES -> {
            val speaker = CutsceneJson.string(json, "speaker", "")
            val text = CutsceneJson.string(json, "text", "")
            if (speaker.isBlank()) text else "$speaker: $text"
        }
        ClipKind.SOUNDS -> CutsceneJson.string(json, "sound", "?").substringAfter(':')
        ClipKind.FADES -> String.format(
            Locale.ROOT, "%s %.0f%% → %.0f%%",
            CutsceneJson.string(json, "color", "#000000"),
            CutsceneJson.number(json, "from", 0f) * 100f,
            CutsceneJson.number(json, "to", 1f) * 100f,
        )
        ClipKind.VFX -> {
            val action = CutsceneJson.string(json, "action", "play").lowercase(Locale.ROOT)
            val effect = CutsceneJson.string(json, "effect", "").substringAfter(':')
            val name = CutsceneJson.string(json, "name", "")
            listOf(action, effect.ifBlank { name }).filter { it.isNotBlank() }.joinToString(" ")
        }
        ClipKind.POSTFX -> CutsceneJson.string(json, "preset", "?").substringAfter(':')
        ClipKind.VIDEOS -> CutsceneJson.string(json, "video", "?").substringAfterLast('/')
        ClipKind.TAKES -> CutsceneJson.string(json, "take", "?").substringAfterLast('/').removeSuffix(".smereplay")
        ClipKind.MARKERS -> CutsceneJson.string(json, "name", "marker")
    }

    private fun template(kind: ClipKind, time: Float, count: Int): JsonObject {
        val json = JsonObject()
        val at = CutsceneSession.round(time, 1000f)
        when (kind) {
            ClipKind.SUBTITLES -> {
                json.addProperty("text", "Новый субтитр")
                json.addProperty("start", at)
                json.addProperty("duration", 2f)
                json.addProperty("fadeIn", 0.25f)
                json.addProperty("fadeOut", 0.25f)
                json.addProperty("color", "#FFFFFF")
                json.addProperty("position", "BOTTOM")
            }
            ClipKind.SOUNDS -> {
                json.addProperty("sound", "minecraft:block.note_block.bell")
                json.addProperty("tick", at)
                json.addProperty("volume", 1f)
                json.addProperty("pitch", 1f)
            }
            ClipKind.FADES -> {
                json.addProperty("start", at)
                json.addProperty("duration", 1f)
                json.addProperty("color", "#000000")
                json.addProperty("from", 0f)
                json.addProperty("to", 1f)
            }
            ClipKind.VFX -> {
                json.addProperty("tick", at)
                json.addProperty("action", "play")
                json.addProperty("name", "fx${count + 1}")
                val effect = com.dimalab.storymodengine.client.vfx.compile.VfxRegistry.ids().map { it.toString() }.sorted().firstOrNull()
                if (effect != null) json.addProperty("effect", effect)
                val position = JsonArray()
                position.add(0f)
                position.add(1f)
                position.add(0f)
                json.add("position", position)
            }
            ClipKind.POSTFX -> {
                val preset = com.dimalab.storymodengine.client.postfx.PostFxPresets.all().firstOrNull()?.id?.toString() ?: "storymodengine:glitch"
                json.addProperty("preset", preset)
                json.addProperty("start", at)
                json.addProperty("duration", 2f)
                json.addProperty("strength", 1f)
            }
            ClipKind.VIDEOS -> {
                val video = com.dimalab.storymodengine.client.video.VideoSources.assetIds().firstOrNull()?.toString().orEmpty()
                val length = video.takeIf { it.isNotBlank() }
                    ?.let { com.dimalab.storymodengine.client.video.VideoSource.parse(it) }
                    ?.let { com.dimalab.storymodengine.client.video.VideoThumbnails.info(it)?.duration }
                json.addProperty("video", video)
                json.addProperty("start", at)
                json.addProperty("duration", CutsceneSession.round((length ?: 5.0).toFloat().coerceIn(0.5f, 600f), 1000f))
                json.addProperty("offset", 0f)
                json.addProperty("volume", 1f)
                json.addProperty("fit", "contain")
                json.addProperty("opacity", 1f)
                json.addProperty("fadeIn", 0f)
                json.addProperty("fadeOut", 0f)
            }
            ClipKind.TAKES -> {
                val take = com.dimalab.storymodengine.client.replay.TakeLibrary.ids().firstOrNull()
                val summary = take?.let { com.dimalab.storymodengine.client.replay.TakeLibrary.summary(it) }
                json.addProperty("take", take?.toString().orEmpty())
                json.addProperty("start", at)
                json.addProperty("duration", CutsceneSession.round(((summary?.header?.durationTicks ?: 100) / 20f).coerceIn(0.5f, 3600f), 1000f))
                json.addProperty("offset", 0f)
                json.addProperty("placement", "world")
                if (summary != null) json.add("pivot", TakeClipJson.pivot(summary.header))
                json.addProperty("blocks", true)
                json.addProperty("sounds", true)
                json.addProperty("particles", true)
                json.addProperty("environment", false)
                json.addProperty("hideLive", true)
                json.addProperty("volume", 1f)
            }
            ClipKind.MARKERS -> {
                json.addProperty("name", "marker${count + 1}")
                json.addProperty("tick", at)
            }
        }
        return json
    }
}

object TakeClipJson {

    fun pivot(header: com.dimalab.storymodengine.common.replay.TakeHeader): JsonObject {
        val pivot = JsonObject()
        pivot.addProperty("x", CutsceneSession.round(header.originX.toFloat(), 1000f))
        pivot.addProperty("y", CutsceneSession.round(header.originY.toFloat(), 1000f))
        pivot.addProperty("z", CutsceneSession.round(header.originZ.toFloat(), 1000f))
        pivot.addProperty("yaw", CutsceneSession.round(header.originYaw, 100f))
        return pivot
    }

    fun excluded(json: JsonObject): Set<Int> =
        json.get("excluded")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { runCatching { it.asInt }.getOrNull() }?.toSet() ?: emptySet()

    fun excludedJson(ids: Set<Int>): JsonArray {
        val array = JsonArray()
        ids.sorted().forEach { array.add(it) }
        return array
    }
}

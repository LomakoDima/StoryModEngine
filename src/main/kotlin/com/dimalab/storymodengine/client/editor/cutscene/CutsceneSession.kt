package com.dimalab.storymodengine.client.editor.cutscene

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.ui.timeline.AnimProperty
import com.dimalab.storymodengine.client.ui.timeline.ChannelCurve
import com.dimalab.storymodengine.client.ui.timeline.FloatPropertyType
import com.dimalab.storymodengine.client.ui.timeline.HandleMode
import com.dimalab.storymodengine.client.ui.timeline.KeyInterpolation
import com.dimalab.storymodengine.client.ui.timeline.KeyTangent
import com.dimalab.storymodengine.client.ui.timeline.Keyframe
import com.dimalab.storymodengine.client.ui.timeline.PropertyType
import com.dimalab.storymodengine.client.ui.timeline.RotationPropertyType
import com.dimalab.storymodengine.client.ui.timeline.TimelineController
import com.dimalab.storymodengine.client.ui.timeline.TrackGroup
import com.dimalab.storymodengine.client.ui.timeline.TrackSpan
import com.dimalab.storymodengine.client.ui.timeline.VectorPropertyType
import com.dimalab.storymodengine.common.cinematic.curve.CurveFocus
import com.dimalab.storymodengine.common.cinematic.curve.CurveHandles
import com.dimalab.storymodengine.common.cinematic.curve.CurveInterp
import com.dimalab.storymodengine.common.cinematic.curve.CurveJson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.minecraft.client.Minecraft
import org.joml.Vector3f
import org.lwjgl.glfw.GLFW
import java.util.Locale

class CameraPose(val position: Vector3f, val yaw: Float, val pitch: Float, val roll: Float, val fov: Float)

enum class ShotTransition(val id: String, val title: String) {
    CUT("cut", "Склейка"),
    CROSSFADE("crossfade", "Наплыв"),
    FADE("fade", "Затемнение");

    companion object {
        fun of(id: String?): ShotTransition = entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: CUT
    }
}

private val SHOT_PALETTE = intArrayOf(
    0xFF5B9BF0.toInt(), 0xFFF0A63A.toInt(), 0xFF6BD68A.toInt(), 0xFFE08FD6.toInt(), 0xFF6BD6D6.toInt(), 0xFFD6A06B.toInt(),
)

private class ChannelSlot(val property: String, val channel: Int, val section: String?, val key: String)

private val CAMERA_SLOTS = listOf(
    ChannelSlot(CutsceneSession.POSITION, 0, "translation", "x"),
    ChannelSlot(CutsceneSession.POSITION, 1, "translation", "y"),
    ChannelSlot(CutsceneSession.POSITION, 2, "translation", "z"),
    ChannelSlot(CutsceneSession.ROTATION, 0, "rotation", "pitch"),
    ChannelSlot(CutsceneSession.ROTATION, 1, "rotation", "yaw"),
    ChannelSlot(CutsceneSession.ROTATION, 2, "rotation", "roll"),
    ChannelSlot(CutsceneSession.FOV, 0, null, "fov"),
)

private val FOCUS_SLOTS = listOf(
    ChannelSlot(CutsceneSession.FOCUS, 0, CutsceneSession.FOCUS_SECTION, "distance"),
    ChannelSlot(CutsceneSession.FOCUS, 1, CutsceneSession.FOCUS_SECTION, "strength"),
    ChannelSlot(CutsceneSession.FOCUS, 2, CutsceneSession.FOCUS_SECTION, "range"),
    ChannelSlot(CutsceneSession.FOCUS, 3, CutsceneSession.FOCUS_SECTION, "auto"),
)

private val SLOTS = CAMERA_SLOTS + FOCUS_SLOTS

private val CAST_SLOTS = listOf(
    ChannelSlot(CutsceneSession.POSITION, 0, "curves", "x"),
    ChannelSlot(CutsceneSession.POSITION, 1, "curves", "y"),
    ChannelSlot(CutsceneSession.POSITION, 2, "curves", "z"),
    ChannelSlot(CutsceneSession.ROTATION, 0, "curves", "pitch"),
    ChannelSlot(CutsceneSession.ROTATION, 1, "curves", "yaw"),
    ChannelSlot(CutsceneSession.ROTATION, 2, "curves", "headYaw"),
)

private const val CAST_COLOR = 0xFFD0705A.toInt()

class CutsceneSession(val document: CutsceneDocument) {

    val timeline = TimelineController()

    var selectedShot by mutableStateOf(0)

    private var suppress = false
    private var builtFor = -1
    private val expanded = HashSet<String>()
    private val collapsed = HashSet<String>()
    private var gesture = 0
    private var mouseWasDown = false

    init {
        timeline.snap = 0.05f
        timeline.loop = false
        timeline.onChanged = { commit() }
        timeline.onHideProperty = { property -> property.listed = true }
        timeline.onHideGroup = { group -> group.listed = true }
        timeline.onClipChanged = { _, clip ->
            if (!suppress && document.editable) {
                CutsceneClips.write(document.root, clip)
                document.edited(mergeKey())
                builtFor = document.revision
            }
        }
        timeline.onClipAdd = { lane, time ->
            val kind = ClipKind.of(lane.id)
            if (kind != null && document.editable) {
                val id = CutsceneClips.add(document.root, kind, time)
                document.edited()
                timeline.selectedClipId = id
            }
        }
        timeline.onClipRemove = { _, clip ->
            if (document.editable) {
                CutsceneClips.remove(document.root, clip.id)
                timeline.selectedClipId = null
                document.edited()
            }
        }
        timeline.onClipDuplicate = { _, clip ->
            if (document.editable) {
                val id = CutsceneClips.duplicate(document.root, clip.id)
                document.edited()
                timeline.selectedClipId = id
            }
        }
    }

    fun sync() {
        if (builtFor == document.revision) return
        load()
    }

    private var stateFor: String? = null

    fun exportState() {
        val name = stateFor ?: return
        harvestLayout()
        val state = document.cutsceneState(name)
        state.addProperty("pixelsPerSecond", timeline.pixelsPerSecond)
        state.addProperty("scroll", timeline.scroll)
        state.addProperty("view", timeline.view.name)
        state.addProperty("snap", timeline.snap)
        state.addProperty("loop", timeline.loop)
        state.addProperty("time", timeline.currentTime)
        state.addProperty("shot", selectedShot)
        state.addProperty("graphLower", timeline.graphLower)
        state.addProperty("graphUpper", timeline.graphUpper)
        state.add("collapsed", JsonArray().also { array -> collapsed.forEach { array.add(it) } })
        state.add("expanded", JsonArray().also { array -> expanded.forEach { array.add(it) } })
    }

    private fun applyState(): Float? {
        val state = document.cutsceneState()
        stateFor = document.current
        collapsed.clear()
        expanded.clear()
        state.get("collapsed")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { collapsed += it.asString }
        state.get("expanded")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { expanded += it.asString }
        if (!state.has("pixelsPerSecond")) return null
        timeline.pixelsPerSecond = CutsceneJson.number(state, "pixelsPerSecond", timeline.pixelsPerSecond)
        timeline.scroll = CutsceneJson.number(state, "scroll", 0f)
        timeline.view = runCatching { com.dimalab.storymodengine.client.ui.timeline.SequencerView.valueOf(CutsceneJson.string(state, "view", "KEYS")) }
            .getOrDefault(com.dimalab.storymodengine.client.ui.timeline.SequencerView.KEYS)
        timeline.snap = CutsceneJson.number(state, "snap", timeline.snap)
        timeline.loop = state.get("loop")?.takeIf { it.isJsonPrimitive }?.asBoolean ?: timeline.loop
        timeline.graphLower = CutsceneJson.number(state, "graphLower", timeline.graphLower)
        timeline.graphUpper = CutsceneJson.number(state, "graphUpper", timeline.graphUpper)
        selectedShot = state.get("shot")?.takeIf { it.isJsonPrimitive }?.asInt ?: 0
        return CutsceneJson.number(state, "time", 0f)
    }

    private fun harvestLayout() {
        for (group in timeline.groups) {
            if (group.collapsed) collapsed += group.id else collapsed -= group.id
            for (property in group.properties) {
                if (property.expanded) expanded += property.id else expanded -= property.id
            }
        }
    }

    fun load() {
        var time = timeline.currentTime
        if (stateFor != document.current) {
            applyState()?.let { time = it }
        } else {
            harvestLayout()
        }
        suppress = true
        timeline.clear()
        val root = document.root
        timeline.workAreaEnd = CutsceneJson.duration(root).coerceAtLeast(0.1f)
        timeline.groups.add(CutsceneClips.group(root, CutsceneClips.GROUP in collapsed))
        timeline.groups.add(environmentGroup(root))
        val shots = CutsceneJson.shots(root)
        for ((index, shot) in shots.withIndex()) {
            timeline.groups.add(buildGroup(index, shot))
        }
        for ((index, actor) in CastBake.castActors(root)) {
            timeline.groups.add(castGroup(index, actor))
        }
        selectedShot = selectedShot.coerceIn(0, (shots.size - 1).coerceAtLeast(0))
        timeline.followPlayhead(time)
        builtFor = document.revision
        suppress = false
    }

    private fun buildGroup(index: Int, shot: JsonObject): TrackGroup {
        val start = CutsceneJson.number(shot, "start", 0f)
        val duration = CutsceneJson.number(shot, "duration", 1f)
        val transition = ShotTransition.of(CutsceneJson.string(shot, "transition", "cut"))
        val group = TrackGroup(groupId(index), "Кадр ${index + 1}", SHOT_PALETTE[index % SHOT_PALETTE.size])
        group.structural = true
        group.listed = true
        group.collapsed = group.id in collapsed
        group.span = TrackSpan(start, start + duration, false)
        group.caption = buildString {
            append(fmt(start)).append("–").append(fmt(start + duration)).append(" с · ").append(transition.title.lowercase(Locale.ROOT))
            cameraBinding(index)?.let { append(" · ").append(it) }
        }
        val camera = CutsceneJson.camera(shot)
        group.properties.add(property(index, POSITION, "Положение", VectorPropertyType(), floatArrayOf(0f, 0f, 0f)))
        group.properties.add(property(index, ROTATION, "Поворот", RotationPropertyType(), floatArrayOf(0f, 0f, 0f)))
        group.properties.add(property(index, FOV, "Угол обзора", FloatPropertyType("FOV", 1f, 170f), floatArrayOf(DEFAULT_FOV)))
        group.properties.add(
            property(
                index, FOCUS, "Фокус", FocusPropertyType,
                floatArrayOf(CurveFocus.DEFAULT_DISTANCE, CurveFocus.DEFAULT_STRENGTH, CurveFocus.DEFAULT_RANGE, 0f),
            ),
        )
        for (slot in SLOTS) {
            val property = group.properties.first { it.id == propertyId(index, slot.property) }
            val curve = property.curves[slot.channel]
            val owner = if (slot.section == null) camera else camera.get(slot.section)?.takeIf { it.isJsonObject }?.asJsonObject
            fill(curve, owner?.get(slot.key))
        }
        return group
    }

    private fun castGroup(index: Int, actor: JsonObject): TrackGroup {
        val name = CutsceneJson.string(actor, "name", "actor${index + 1}")
        val group = TrackGroup(castGroupId(index), "Актёр: $name", CAST_COLOR)
        group.structural = true
        group.listed = true
        group.collapsed = group.id in collapsed
        val spawn = CutsceneJson.number(actor, "spawn", 0f)
        val end = if (actor.has("end")) CutsceneJson.number(actor, "end", spawn + 1f) else CutsceneJson.duration(document.root)
        group.span = TrackSpan(spawn, end, false)
        val link = actor.get("take")?.takeIf { it.isJsonObject }?.asJsonObject
        val source = actor.get("source")?.takeIf { it.isJsonObject }?.asJsonObject
        group.caption = buildString {
            append(fmt(spawn)).append("–").append(fmt(end)).append(" с")
            if (link != null) append(" · из записи ").append(CutsceneJson.string(link, "take", "?").substringAfterLast('/').removeSuffix(".smereplay"))
            else if (source != null) append(" · ").append(CutsceneJson.string(source, "kind", "entity"))
        }
        val curves = actor.get("curves")?.takeIf { it.isJsonObject }?.asJsonObject
        val position = castProperty(index, POSITION, "Положение", VectorPropertyType(), floatArrayOf(0f, 0f, 0f))
        val rotation = castProperty(index, ROTATION, "Поворот", ActorRotationType, floatArrayOf(0f, 0f, 0f))
        group.properties.add(position)
        group.properties.add(rotation)
        for (slot in CAST_SLOTS) {
            val property = if (slot.property == POSITION) position else rotation
            fill(property.curves[slot.channel], curves?.get(slot.key))
        }
        return group
    }

    private fun castProperty(index: Int, kind: String, name: String, type: PropertyType, defaults: FloatArray): AnimProperty {
        val property = AnimProperty(castPropertyId(index, kind), name, type, defaults)
        property.curves.forEach { it.shared = true }
        property.listed = true
        property.expanded = property.id in expanded
        return property
    }

    private fun environmentGroup(root: JsonObject): TrackGroup {
        val group = TrackGroup(ENVIRONMENT, "Окружение", 0xFF6BD6D6.toInt())
        group.structural = true
        group.listed = true
        group.collapsed = ENVIRONMENT in collapsed
        group.caption = "время суток и погода"
        val environment = root.get("environment")?.takeIf { it.isJsonObject }?.asJsonObject
        val time = AnimProperty(TIME_OF_DAY, "Время суток", DayTimeType, floatArrayOf(6000f))
        val weather = AnimProperty(WEATHER, "Погода", WeatherType, floatArrayOf(0f))
        for (property in listOf(time, weather)) {
            property.curves.forEach { it.shared = true }
            property.listed = true
            property.expanded = property.id in expanded
            group.properties.add(property)
        }
        fill(time.curves[0], environment?.get("time"))
        fill(weather.curves[0], environment?.get("weather"))
        return group
    }

    private fun property(index: Int, kind: String, name: String, type: PropertyType, defaults: FloatArray): AnimProperty {
        val property = AnimProperty(propertyId(index, kind), name, type, defaults)
        property.curves.forEach { it.shared = true }
        property.listed = true
        property.expanded = property.id in expanded
        return property
    }

    private fun fill(curve: ChannelCurve, element: com.google.gson.JsonElement?) {
        val channel = CurveJson.channel(element, false)
        for (key in channel.keys) {
            curve.keyframes.add(
                Keyframe(
                    key.time,
                    key.value,
                    when (key.interp) {
                        CurveInterp.CONSTANT -> KeyInterpolation.CONSTANT
                        CurveInterp.LINEAR -> KeyInterpolation.LINEAR
                        CurveInterp.BEZIER -> KeyInterpolation.BEZIER
                    },
                    when (key.handles) {
                        CurveHandles.AUTO -> HandleMode.AUTO
                        CurveHandles.FREE -> HandleMode.FREE
                        CurveHandles.MIRRORED -> HandleMode.MIRRORED
                        CurveHandles.ALIGNED -> HandleMode.ALIGNED
                    },
                    KeyTangent(key.inTime, key.inValue),
                    KeyTangent(key.outTime, key.outValue),
                ),
            )
        }
        curve.sort()
    }

    fun commit() {
        if (suppress || !document.editable) return
        val root = document.root
        root.addProperty("duration", round(timeline.workAreaEnd, 1000f))
        val shots = CutsceneJson.shots(root)
        for ((index, shot) in shots.withIndex()) {
            val group = timeline.groups.firstOrNull { it.id == groupId(index) } ?: continue
            val camera = CutsceneJson.camera(shot)
            for (slot in CAMERA_SLOTS) {
                val property = group.properties.firstOrNull { it.id == propertyId(index, slot.property) } ?: continue
                val keys = write(property.curves[slot.channel])
                if (slot.section == null) camera.add(slot.key, keys) else CutsceneJson.child(camera, slot.section).add(slot.key, keys)
            }
            val focus = JsonObject()
            for (slot in FOCUS_SLOTS) {
                val property = group.properties.firstOrNull { it.id == propertyId(index, slot.property) } ?: continue
                val curve = property.curves[slot.channel]
                if (curve.keyframes.isNotEmpty()) focus.add(slot.key, write(curve))
            }
            if (focus.size() == 0) camera.remove(FOCUS_SECTION) else camera.add(FOCUS_SECTION, focus)
        }
        for ((index, actor) in CastBake.castActors(root)) {
            val group = timeline.groups.firstOrNull { it.id == castGroupId(index) } ?: continue
            val curves = CutsceneJson.child(actor, "curves")
            for (slot in CAST_SLOTS) {
                val property = group.properties.firstOrNull { it.id == castPropertyId(index, slot.property) } ?: continue
                curves.add(slot.key, write(property.curves[slot.channel]))
            }
        }
        val environmentGroup = timeline.groups.firstOrNull { it.id == ENVIRONMENT }
        if (environmentGroup != null) {
            val environment = JsonObject()
            environmentGroup.properties.firstOrNull { it.id == TIME_OF_DAY }?.curves?.get(0)?.takeIf { it.keyframes.isNotEmpty() }
                ?.let { environment.add("time", write(it)) }
            environmentGroup.properties.firstOrNull { it.id == WEATHER }?.curves?.get(0)?.takeIf { it.keyframes.isNotEmpty() }
                ?.let { environment.add("weather", write(it)) }
            if (environment.size() == 0) root.remove("environment") else root.add("environment", environment)
        }
        document.edited(mergeKey())
        builtFor = document.revision
    }

    fun setClipField(id: String, key: String, value: Any?, merge: Boolean = true) {
        if (!document.editable) return
        val json = CutsceneClips.element(document.root, id) ?: return
        when (value) {
            null -> json.remove(key)
            is Number -> json.addProperty(key, value)
            is Boolean -> json.addProperty(key, value)
            is String -> json.addProperty(key, value)
            is com.google.gson.JsonElement -> json.add(key, value)
            else -> json.addProperty(key, value.toString())
        }
        document.edited(if (merge) "clip:$id:$key" else null)
    }

    fun commitDuration() {
        val stored = CutsceneJson.duration(document.root)
        if (kotlin.math.abs(stored - timeline.workAreaEnd) < 1e-4f) return
        commit()
    }

    private fun write(curve: ChannelCurve): JsonArray {
        val array = JsonArray()
        for (key in curve.keyframes) {
            val json = JsonObject()
            json.addProperty("t", round(key.time, 1000f))
            json.addProperty("v", round(key.value, 10000f))
            when (key.interpolation) {
                KeyInterpolation.CONSTANT -> json.addProperty("i", CurveInterp.CONSTANT.id)
                KeyInterpolation.LINEAR -> json.addProperty("i", CurveInterp.LINEAR.id)
                KeyInterpolation.BEZIER -> Unit
            }
            if (key.handleMode != HandleMode.AUTO) {
                json.addProperty(
                    "h",
                    when (key.handleMode) {
                        HandleMode.FREE -> CurveHandles.FREE.id
                        HandleMode.MIRRORED -> CurveHandles.MIRRORED.id
                        else -> CurveHandles.ALIGNED.id
                    },
                )
                json.add("in", pair(key.incoming))
                json.add("out", pair(key.outgoing))
            }
            array.add(json)
        }
        return array
    }

    private fun pair(tangent: KeyTangent): JsonArray {
        val array = JsonArray()
        array.add(round(tangent.time, 10000f))
        array.add(round(tangent.value, 10000f))
        return array
    }

    private fun mergeKey(): String? {
        val window = Minecraft.getInstance().window.window
        val down = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS
        if (down && !mouseWasDown) gesture++
        mouseWasDown = down
        return if (down) "sequencer:$gesture" else null
    }

    fun shotCount(): Int = CutsceneJson.shots(document.root).size

    fun shotAt(time: Float): Int? {
        var found: Int? = null
        for ((index, shot) in CutsceneJson.shots(document.root).withIndex()) {
            val start = CutsceneJson.number(shot, "start", 0f)
            val duration = CutsceneJson.number(shot, "duration", 0f)
            if (time >= start - 1e-4f && time < start + duration - 1e-4f) found = index
        }
        return found
    }

    fun shotJson(index: Int): JsonObject? = CutsceneJson.shots(document.root).getOrNull(index)

    fun addShot() {
        if (!document.editable) return
        val shots = CutsceneJson.shots(document.root)
        val last = shots.lastOrNull()
        val start = if (last == null) 0f else CutsceneJson.number(last, "start", 0f) + CutsceneJson.number(last, "duration", 0f)
        val shot = CutsceneJson.shot(start, NEW_SHOT_DURATION)
        val pose = CutsceneEditing.stateAt(start - 0.05f)
        CutsceneJson.shotsArray(document.root).add(shot)
        val end = start + NEW_SHOT_DURATION
        if (CutsceneJson.duration(document.root) < end) document.root.addProperty("duration", round(end, 1000f))
        if (pose != null) {
            val frame = document.frame()
            val local = frame.toLocal(pose.position())
            val yawPitch = com.dimalab.storymodengine.api.math.Angles.toYawPitch(pose.rotation())
            val camera = CutsceneJson.camera(shot)
            val values = floatArrayOf(local.x, local.y, local.z, yawPitch[1], yawPitch[0] - frame.yaw(), pose.roll(), pose.fov())
            for ((slotIndex, slot) in CAMERA_SLOTS.withIndex()) {
                val keys = JsonArray()
                val key = JsonObject()
                key.addProperty("t", round(start, 1000f))
                key.addProperty("v", round(values[slotIndex], 10000f))
                keys.add(key)
                if (slot.section == null) camera.add(slot.key, keys) else CutsceneJson.child(camera, slot.section).add(slot.key, keys)
            }
        }
        selectedShot = shots.size
        document.edited()
    }

    fun removeShot(index: Int) {
        if (!document.editable) return
        val array = CutsceneJson.shotsArray(document.root)
        if (array.size() <= 1 || index !in 0 until array.size()) return
        array.remove(index)
        shiftCameraBindings(index)
        selectedShot = selectedShot.coerceAtMost(array.size() - 1)
        document.edited()
    }

    fun setShotTiming(index: Int, start: Float?, duration: Float?) {
        val shot = shotJson(index) ?: return
        if (!document.editable) return
        start?.let { shot.addProperty("start", round(it.coerceAtLeast(0f), 1000f)) }
        duration?.let { shot.addProperty("duration", round(it.coerceAtLeast(0.05f), 1000f)) }
        val end = CutsceneJson.number(shot, "start", 0f) + CutsceneJson.number(shot, "duration", 0f)
        if (CutsceneJson.duration(document.root) < end) document.root.addProperty("duration", round(end, 1000f))
        document.edited("shot:$index:timing")
    }

    fun setTransition(index: Int, transition: ShotTransition) {
        val shot = shotJson(index) ?: return
        if (!document.editable) return
        shot.addProperty("transition", transition.id)
        if (transition != ShotTransition.CUT && !shot.has("transitionDuration")) shot.addProperty("transitionDuration", 0.5f)
        document.edited()
    }

    fun setTransitionDuration(index: Int, seconds: Float) {
        val shot = shotJson(index) ?: return
        if (!document.editable) return
        shot.addProperty("transitionDuration", round(seconds.coerceAtLeast(0f), 1000f))
        document.edited("shot:$index:transition")
    }

    private fun cameras(): JsonObject = CutsceneJson.child(document.cutsceneState(), "cameras")

    fun cameraBinding(index: Int): String? =
        cameras().get(index.toString())?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }

    fun bindCamera(index: Int, name: String?) {
        if (shotJson(index) == null || !document.editable) return
        if (name.isNullOrBlank()) cameras().remove(index.toString()) else cameras().addProperty(index.toString(), name)
        document.stateChanged()
    }

    private fun shiftCameraBindings(removed: Int) {
        val bindings = cameras()
        val shifted = JsonObject()
        for (key in bindings.keySet()) {
            val index = key.toIntOrNull() ?: continue
            if (index == removed) continue
            shifted.add((if (index > removed) index - 1 else index).toString(), bindings.get(key))
        }
        document.cutsceneState().add("cameras", shifted)
    }

    fun captureKey(pose: CameraPose): Boolean {
        if (!document.editable) return false
        val time = timeline.currentTime
        val shotIndex = shotAt(time) ?: selectedShot
        val group = timeline.groups.firstOrNull { it.id == groupId(shotIndex) } ?: return false
        val frame = document.frame()
        val local = frame.toLocal(Vector3f(pose.position))
        val values = floatArrayOf(local.x, local.y, local.z, pose.pitch, pose.yaw - frame.yaw(), pose.roll, pose.fov)
        for ((slotIndex, slot) in CAMERA_SLOTS.withIndex()) {
            val property = group.properties.firstOrNull { it.id == propertyId(shotIndex, slot.property) } ?: continue
            val curve = property.curves[slot.channel]
            var value = values[slotIndex]
            if (curve.keyframes.isNotEmpty()) value = curve.spec.unwrap(value, curve.valueAt(time, property.defaultOf(slot.channel)))
            value = curve.spec.normalize(value)
            val existing = curve.keyAt(time)
            if (existing != null) {
                existing.value = value
            } else {
                curve.keyframes.add(Keyframe(time, value))
                curve.sort()
            }
        }
        selectedShot = shotIndex
        commit()
        return true
    }

    fun setOrigin(x: Float, y: Float, z: Float, yaw: Float, keepWorld: Boolean) {
        if (!document.editable) return
        val root = document.root
        val old = CutsceneJson.origin(root)
        if (keepWorld) {
            val oldFrame = old.frame()
            val next = com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin(x, y, z, old.yaw()).frame()
            val shift = next.toLocal(oldFrame.toWorld(Vector3f()))
            for (shot in CutsceneJson.shots(root)) {
                val camera = CutsceneJson.camera(shot)
                camera.get("lookAt")?.takeIf { it.isJsonObject }?.asJsonObject?.let { target ->
                    if (CutsceneJson.string(target, "type", "") == "position") {
                        target.addProperty("x", round(CutsceneJson.number(target, "x", 0f) + shift.x, 10000f))
                        target.addProperty("y", round(CutsceneJson.number(target, "y", 0f) + shift.y, 10000f))
                        target.addProperty("z", round(CutsceneJson.number(target, "z", 0f) + shift.z, 10000f))
                    }
                }
                val translation = camera.get("translation")?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                shiftKeys(translation, "x", shift.x)
                shiftKeys(translation, "y", shift.y)
                shiftKeys(translation, "z", shift.z)
            }
            root.add("origin", CutsceneJson.originJson(com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin(x, y, z, old.yaw())))
        } else {
            root.add("origin", CutsceneJson.originJson(com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin(x, y, z, yaw)))
        }
        document.edited("origin")
    }

    private fun shiftKeys(owner: JsonObject, name: String, delta: Float) {
        val keys = owner.get(name)?.takeIf { it.isJsonArray }?.asJsonArray ?: return
        for (element in keys) {
            val key = element.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            key.addProperty("v", round(CutsceneJson.number(key, "v", 0f) + delta, 10000f))
        }
    }

    fun keyTimes(index: Int): List<Float> {
        val group = timeline.groups.firstOrNull { it.id == groupId(index) } ?: return emptyList()
        val position = group.properties.firstOrNull { it.id == propertyId(index, POSITION) } ?: return emptyList()
        return position.curves.flatMap { curve -> curve.keyframes.map { it.time } }.distinct().sorted()
    }

    companion object {
        const val ENVIRONMENT = "environment"
        const val TIME_OF_DAY = "env|time"
        const val WEATHER = "env|weather"
        const val POSITION = "position"
        const val ROTATION = "rotation"
        const val FOV = "fov"
        const val FOCUS = "focus"
        const val FOCUS_SECTION = "focus"
        const val DEFAULT_FOV = 70f
        const val NEW_SHOT_DURATION = 3f

        fun groupId(index: Int) = "shot$index"

        fun propertyId(index: Int, kind: String) = "shot$index|$kind"

        fun castGroupId(index: Int) = "cast$index"

        fun castPropertyId(index: Int, kind: String) = "cast$index|$kind"

        fun round(value: Float, scale: Float): Float = (Math.round(value.toDouble() * scale) / scale.toDouble()).toFloat()

        fun fmt(value: Float): String = String.format(Locale.ROOT, "%.2f", value).trimEnd('0').trimEnd('.')
    }
}

object ActorRotationType : PropertyType {
    override val id = "actor_rotation"
    override val channels = listOf(
        com.dimalab.storymodengine.client.ui.timeline.ChannelSpec("Наклон", com.dimalab.storymodengine.client.ui.timeline.ChannelColors.X, isAngle = true),
        com.dimalab.storymodengine.client.ui.timeline.ChannelSpec("Поворот", com.dimalab.storymodengine.client.ui.timeline.ChannelColors.Y, isAngle = true),
        com.dimalab.storymodengine.client.ui.timeline.ChannelSpec("Голова", com.dimalab.storymodengine.client.ui.timeline.ChannelColors.Z, isAngle = true),
    )
}

object FocusPropertyType : PropertyType {
    override val id = "focus"
    override val channels = listOf(
        com.dimalab.storymodengine.client.ui.timeline.ChannelSpec(
            "Дистанция",
            com.dimalab.storymodengine.client.ui.timeline.ChannelColors.X,
            min = CurveFocus.MIN_DISTANCE,
            max = 256f,
        ),
        com.dimalab.storymodengine.client.ui.timeline.ChannelSpec(
            "Интенсивность",
            com.dimalab.storymodengine.client.ui.timeline.ChannelColors.SCALAR,
            min = 0f,
            max = 1f,
        ),
        com.dimalab.storymodengine.client.ui.timeline.ChannelSpec(
            "Зона резкости",
            com.dimalab.storymodengine.client.ui.timeline.ChannelColors.Y,
            min = 0f,
            max = 64f,
        ),
        com.dimalab.storymodengine.client.ui.timeline.ChannelSpec(
            "Автофокус",
            com.dimalab.storymodengine.client.ui.timeline.ChannelColors.Z,
            sampling = com.dimalab.storymodengine.client.ui.timeline.ChannelSampling.DISCRETE,
            valueOptions = listOf(
                com.dimalab.storymodengine.client.ui.timeline.ChannelValueOption(0f, "выкл"),
                com.dimalab.storymodengine.client.ui.timeline.ChannelValueOption(1f, "вкл"),
            ),
            min = 0f,
            max = 1f,
        ),
    )
}

object DayTimeType : PropertyType {
    override val id = "daytime"
    override val channels = listOf(
        com.dimalab.storymodengine.client.ui.timeline.ChannelSpec(
            "Время",
            com.dimalab.storymodengine.client.ui.timeline.ChannelColors.SCALAR,
            formatter = ::clock,
        ),
    )

    fun clock(ticks: Float): String {
        val day = ((ticks % 24000f) + 24000f) % 24000f
        val hours = ((day / 1000f + 6f) % 24f)
        val hour = hours.toInt()
        val minute = ((hours - hour) * 60f).toInt().coerceIn(0, 59)
        return String.format(Locale.ROOT, "%02d:%02d", hour, minute)
    }
}

object WeatherType : PropertyType {
    override val id = "weather"
    override val channels = listOf(
        com.dimalab.storymodengine.client.ui.timeline.ChannelSpec(
            "Погода",
            com.dimalab.storymodengine.client.ui.timeline.ChannelColors.Z,
            sampling = com.dimalab.storymodengine.client.ui.timeline.ChannelSampling.DISCRETE,
            valueOptions = listOf(
                com.dimalab.storymodengine.client.ui.timeline.ChannelValueOption(0f, "ясно"),
                com.dimalab.storymodengine.client.ui.timeline.ChannelValueOption(1f, "дождь"),
                com.dimalab.storymodengine.client.ui.timeline.ChannelValueOption(2f, "гроза"),
            ),
            min = 0f,
            max = 2f,
        ),
    )
}

package com.dimalab.storymodengine.client.editor.assetedit.anim

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.runtime.SmeRuntimeClient
import com.dimalab.storymodengine.client.ui.timeline.AnimProperty
import com.dimalab.storymodengine.client.ui.timeline.ChannelCurve
import com.dimalab.storymodengine.client.ui.timeline.ChannelColors
import com.dimalab.storymodengine.client.ui.timeline.HandleMode
import com.dimalab.storymodengine.client.ui.timeline.KeyInterpolation
import com.dimalab.storymodengine.client.ui.timeline.KeyTangent
import com.dimalab.storymodengine.client.ui.timeline.Keyframe
import com.dimalab.storymodengine.client.ui.timeline.RotationPropertyType
import com.dimalab.storymodengine.client.ui.timeline.TimelineController
import com.dimalab.storymodengine.client.ui.timeline.TrackGroup
import com.dimalab.storymodengine.client.ui.timeline.VectorPropertyType
import com.dimalab.storymodengine.common.cinematic.curve.CurveHandles
import com.dimalab.storymodengine.common.cinematic.curve.CurveInterp
import com.dimalab.storymodengine.common.cinematic.curve.CurveJson
import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.model.AnimationClip
import com.dimalab.storymodengine.common.model.ModelDefinition
import com.dimalab.storymodengine.common.model.anim.AnimationLibrary
import com.dimalab.storymodengine.common.runtime.SmeChange
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.PackType
import kotlin.math.roundToInt

class ClipEditSession(val definition: ModelDefinition, val library: ResourceLocation, clip: String) {

    val timeline = TimelineController()

    var clipName by mutableStateOf(clip)
        private set
    var dirty by mutableStateOf(false)
        private set
    var loop by mutableStateOf(false)
    var baked by mutableStateOf<AnimationClip?>(null)
        private set

    private val file: ResourceLocation = AnimationLibrary.fileFor(library)
    private var root: JsonObject = read()
    private var suppress = false

    init {
        timeline.onChanged = { commit() }
        rebuild()
    }

    val bones: List<String>
        get() = definition.allNodes().filter { it.mesh() == null && it.name() != null && it.children().isNotEmpty() }
            .mapNotNull { it.name() }.distinct()

    private fun read(): JsonObject {
        ProjectPack.readJson(file)?.let { return it }
        val resource = Minecraft.getInstance().resourceManager.getResource(file).orElse(null) ?: return JsonObject().also { it.addProperty("format", AnimationLibrary.FORMAT) }
        return resource.open().use { JsonParser.parseReader(it.reader(Charsets.UTF_8)).asJsonObject }
    }

    private fun clips(): JsonObject {
        if (!root.has("clips") || !root.get("clips").isJsonObject) root.add("clips", JsonObject())
        return root.getAsJsonObject("clips")
    }

    private fun clipJson(): JsonObject {
        val clips = clips()
        if (!clips.has(clipName) || !clips.get(clipName).isJsonObject) {
            clips.add(clipName, JsonObject().also {
                it.addProperty("duration", 1f)
                it.addProperty("loop", false)
                it.add("bones", JsonObject())
            })
        }
        return clips.getAsJsonObject(clipName)
    }

    private fun rebuild() {
        suppress = true
        val json = clipJson()
        timeline.groups.clear()
        timeline.clearSelection()
        loop = json.get("loop")?.asBoolean ?: false
        timeline.workAreaEnd = json.get("duration")?.asFloat ?: 1f
        timeline.loop = loop
        val bones = json.getAsJsonObject("bones") ?: JsonObject()
        for (bone in bones.keySet()) {
            addGroup(bone, bones.getAsJsonObject(bone))
        }
        suppress = false
        bake()
    }

    private fun addGroup(bone: String, json: JsonObject?) {
        val group = TrackGroup(bone, bone, ChannelColors.X)
        group.listed = true
        val rotation = AnimProperty("$bone|rotation", "Поворот", RotationPropertyType(), floatArrayOf(0f, 0f, 0f))
        val translation = AnimProperty("$bone|translation", "Смещение", VectorPropertyType(), floatArrayOf(0f, 0f, 0f))
        for (property in listOf(rotation, translation)) {
            property.curves.forEach { it.shared = true }
            property.listed = true
        }
        val rotationJson = json?.getAsJsonObject("rotation")
        val translationJson = json?.getAsJsonObject("translation")
        AXES.forEachIndexed { index, axis ->
            fill(rotation.curves[index], rotationJson?.get(axis))
            fill(translation.curves[index], translationJson?.get(axis))
        }
        group.properties.add(rotation)
        group.properties.add(translation)
        timeline.groups.add(group)
    }

    fun addBone(bone: String) {
        if (timeline.groups.any { it.id == bone }) return
        addGroup(bone, null)
        commit()
    }

    fun removeBone(bone: String) {
        timeline.groups.removeIf { it.id == bone }
        commit()
    }

    fun setDuration(seconds: Float) {
        timeline.workAreaEnd = seconds.coerceIn(0.05f, 60f)
        commit()
    }

    fun setLooping(value: Boolean) {
        loop = value
        timeline.loop = value
        commit()
    }

    fun commit() {
        if (suppress) return
        val json = clipJson()
        json.addProperty("duration", round(timeline.workAreaEnd, 1000f))
        json.addProperty("loop", loop)
        val bones = JsonObject()
        for (group in timeline.groups) {
            val bone = JsonObject()
            for (property in group.properties) {
                val channels = JsonObject()
                AXES.forEachIndexed { index, axis ->
                    val curve = property.curves[index]
                    if (curve.keyframes.isNotEmpty()) channels.add(axis, write(curve))
                }
                if (channels.size() > 0) bone.add(property.id.substringAfter('|'), channels)
            }
            bones.add(group.id, bone)
        }
        json.add("bones", bones)
        dirty = true
        bake()
    }

    private fun bake() {
        baked = try {
            AnimationLibrary.bake(AnimationLibrary.parseClip(clipName, clipJson()), definition)
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Не удалось собрать клип {}: {}", clipName, e.toString())
            null
        }
    }

    fun duplicate(newName: String) {
        val copy = clipJson().deepCopy()
        clips().add(newName, copy)
        clipName = newName
        rebuild()
        dirty = true
    }

    fun save() {
        try {
            if (!root.has("format")) root.addProperty("format", AnimationLibrary.FORMAT)
            ProjectPack.writeJson(file, root)
            dirty = false
            SmeRuntimeClient.notifyChanged(SmeChange(file, PackType.CLIENT_RESOURCES, ProjectPack.fileFor(file)))
            com.dimalab.storymodengine.client.editor.ui.EditorNotifications.success("Сохранено", "${library.path}: $clipName → ${ProjectPack.NAME}")
        } catch (e: Exception) {
            EngineLog.channel("Editor").error("Не удалось сохранить библиотеку анимаций $library", e)
            com.dimalab.storymodengine.client.editor.ui.EditorNotifications.error("Не удалось сохранить", e.message ?: library.toString())
        }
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

    private fun write(curve: ChannelCurve): JsonArray {
        val array = JsonArray()
        for (key in curve.keyframes) {
            val json = JsonObject()
            json.addProperty("t", round(key.time, 1000f))
            json.addProperty("v", round(key.value, 1000f))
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
                json.add("in", JsonArray().also { it.add(key.incoming.time); it.add(key.incoming.value) })
                json.add("out", JsonArray().also { it.add(key.outgoing.time); it.add(key.outgoing.value) })
            }
            array.add(json)
        }
        return array
    }

    private fun round(value: Float, scale: Float): Float = (value * scale).roundToInt() / scale

    companion object {
        private val AXES = listOf("x", "y", "z")

        fun sourceOf(definition: ModelDefinition, clip: String): ResourceLocation? =
            com.dimalab.storymodengine.common.model.anim.AnimationLibraryLoader.sourceOf(definition, clip)
    }
}

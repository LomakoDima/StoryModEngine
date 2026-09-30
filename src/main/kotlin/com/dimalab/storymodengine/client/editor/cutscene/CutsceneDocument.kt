package com.dimalab.storymodengine.client.editor.cutscene

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.AssetDocument
import com.dimalab.storymodengine.client.editor.assetedit.AssetProperty
import com.dimalab.storymodengine.client.editor.assetedit.DocumentHistory
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.common.cinematic.CutsceneDefinition
import com.dimalab.storymodengine.common.cinematic.anchor.CutsceneFrame
import com.dimalab.storymodengine.common.cinematic.json.CutsceneJsonLoader
import com.dimalab.storymodengine.common.runtime.SmeChange
import com.dimalab.storymodengine.common.runtime.SmeLiveOwner
import com.dimalab.storymodengine.common.runtime.SmeLiveSession
import com.dimalab.storymodengine.common.runtime.SmeRuntime
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.minecraft.server.packs.PackType
import java.util.Locale

class CutsceneDocument(entry: AssetEntry) : AssetDocument(entry), SmeLiveOwner {

    var root: JsonObject = JsonObject()
        private set

    var compiled by mutableStateOf<CutsceneDefinition?>(null)
        private set

    var problem by mutableStateOf<String?>(null)
        private set

    val history = DocumentHistory()

    private var committed = JsonObject()
    private var shipped: JsonObject? = null
    private var fresh = false

    val cutsceneId get() = CutsceneCatalog.cutsceneId(entry.id)

    val version: Int get() = root.get("version")?.takeIf { it.isJsonPrimitive }?.asInt ?: 1

    val inProject: Boolean get() = ProjectPack.containsData(entry.id)

    override val title: String get() = entry.name

    override val editable: Boolean get() = version >= 2

    override val packType: PackType get() = PackType.SERVER_DATA

    override val startsDirty: Boolean get() = fresh

    override val saveHint: String
        get() = "Катсцена запишется в data/${entry.id.namespace}/${entry.id.path} пакета «${ProjectPack.NAME}»"

    override fun properties(): List<AssetProperty> = emptyList()

    override fun info(): List<Pair<String, String>> = listOf(
        "ID" to cutsceneId.toString(),
        "Формат" to "v$version",
        "Длина" to String.format(Locale.ROOT, "%.2f с", CutsceneJson.duration(root)),
        "Кадров" to CutsceneJson.shots(root).size.toString(),
        "Источник" to if (inProject) ProjectPack.NAME else "мод/датапак",
    )

    override fun read() {
        val project = CutsceneCatalog.projectSource(entry.id)
        val loaded = CutsceneCatalog.loadedSource(entry.id)
        if (shipped == null && project == null) shipped = loaded
        val pending = CutsceneDrafts.take(entry.id)
        fresh = pending != null
        root = pending ?: project ?: loaded ?: CutsceneJson.template(CutsceneJson.defaultOrigin())
        committed = root.deepCopy()
        history.reset()
        recompile()
    }

    override fun write() {
        ProjectPack.writeData(entry.id, root)
        if (fresh) {
            fresh = false
            AssetIndex.invalidate()
        }
    }

    fun frame(): CutsceneFrame = CutsceneJson.origin(root).frame()

    fun edited(merge: String? = null) {
        history.record(committed, merge)
        committed = root.deepCopy()
        changed()
        recompile()
        publishLive()
    }

    fun convertToV2() {
        if (version >= 2) return
        root = CutsceneConvert.toV2(root)
        edited()
    }

    fun beginGesture() = history.beginGesture(committed)

    fun endGesture() = history.endGesture(root)

    fun undo(): Boolean {
        val previous = history.undo(root) ?: return false
        replace(previous)
        return true
    }

    fun redo(): Boolean {
        val next = history.redo(root) ?: return false
        replace(next)
        return true
    }

    private fun replace(next: JsonObject) {
        root = next
        committed = root.deepCopy()
        changed()
        recompile()
        publishLive()
    }

    private fun recompile() {
        try {
            compiled = CutsceneJsonLoader.parse(cutsceneId, root)
            problem = null
        } catch (e: Exception) {
            compiled = null
            problem = e.message ?: e.toString()
        }
    }

    private fun publishLive() {
        if (!editable || compiled == null) return
        SmeLiveSession.claim(entry.id, this)
        SmeRuntime.notify(SmeChange(entry.id, PackType.SERVER_DATA, payload = root.deepCopy(), live = true))
    }

    override val liveTitle: String get() = title

    override fun pullFromDisk() {
        load()
    }

    override fun restoreFromDisk() {
        val onDisk = ProjectPack.readData(entry.id) ?: shipped
        SmeRuntime.notify(SmeChange(entry.id, PackType.SERVER_DATA, payload = onDisk?.deepCopy(), deleted = onDisk == null))
    }
}

object CutsceneDrafts {

    private val drafts = HashMap<net.minecraft.resources.ResourceLocation, JsonObject>()

    fun put(file: net.minecraft.resources.ResourceLocation, json: JsonObject) {
        drafts[file] = json
    }

    fun take(file: net.minecraft.resources.ResourceLocation): JsonObject? = drafts.remove(file)
}

object CutsceneJson {

    const val DEFAULT_DURATION = 5f

    fun template(origin: com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin): JsonObject {
        val root = JsonObject()
        root.addProperty("version", 2)
        root.addProperty("duration", DEFAULT_DURATION)
        root.add("origin", originJson(origin))
        val shots = JsonArray()
        shots.add(shot(0f, DEFAULT_DURATION))
        root.add("shots", shots)
        return root
    }

    fun defaultOrigin(): com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin {
        val player = net.minecraft.client.Minecraft.getInstance().player
            ?: return com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin.IDENTITY
        return com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin(
            player.blockX + 0.5f, player.blockY.toFloat(), player.blockZ + 0.5f, 0f,
        )
    }

    fun shot(start: Float, duration: Float): JsonObject {
        val shot = JsonObject()
        shot.addProperty("start", start)
        shot.addProperty("duration", duration)
        shot.addProperty("transition", "cut")
        val camera = JsonObject()
        camera.add("translation", JsonObject())
        camera.add("rotation", JsonObject())
        camera.add("fov", JsonArray())
        shot.add("camera", camera)
        return shot
    }

    fun duration(root: JsonObject): Float = number(root, "duration", DEFAULT_DURATION)

    fun shots(root: JsonObject): List<JsonObject> {
        val array = root.get("shots")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return array.mapNotNull { it.takeIf { element -> element.isJsonObject }?.asJsonObject }
    }

    fun shotsArray(root: JsonObject): JsonArray {
        val existing = root.get("shots")?.takeIf { it.isJsonArray }?.asJsonArray
        if (existing != null) return existing
        val created = JsonArray()
        root.add("shots", created)
        return created
    }

    fun origin(root: JsonObject): com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin {
        val origin = root.get("origin")?.takeIf { it.isJsonObject }?.asJsonObject
            ?: return com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin.IDENTITY
        return com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin(
            number(origin, "x", 0f), number(origin, "y", 0f), number(origin, "z", 0f), number(origin, "yaw", 0f),
        )
    }

    fun originJson(origin: com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin): JsonObject {
        val json = JsonObject()
        json.addProperty("x", origin.x())
        json.addProperty("y", origin.y())
        json.addProperty("z", origin.z())
        json.addProperty("yaw", origin.yaw())
        return json
    }

    fun camera(shot: JsonObject): JsonObject {
        val existing = shot.get("camera")?.takeIf { it.isJsonObject }?.asJsonObject
        if (existing != null) return existing
        val created = JsonObject()
        shot.add("camera", created)
        return created
    }

    fun child(owner: JsonObject, name: String): JsonObject {
        val existing = owner.get(name)?.takeIf { it.isJsonObject }?.asJsonObject
        if (existing != null) return existing
        val created = JsonObject()
        owner.add(name, created)
        return created
    }

    fun number(owner: JsonObject, key: String, fallback: Float): Float =
        owner.get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asFloat ?: fallback

    fun string(owner: JsonObject, key: String, fallback: String): String =
        owner.get(key)?.takeIf { it.isJsonPrimitive }?.asString ?: fallback

    fun editorBlock(root: JsonObject): JsonObject = child(root, "editor")
}

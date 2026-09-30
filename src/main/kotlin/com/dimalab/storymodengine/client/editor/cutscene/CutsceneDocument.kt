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
import com.dimalab.storymodengine.common.cinematic.format.SmeCutscene
import com.dimalab.storymodengine.common.cinematic.format.SmeCutsceneFile
import com.dimalab.storymodengine.common.cinematic.json.CutsceneJsonLoader
import com.dimalab.storymodengine.common.runtime.SmeChange
import com.dimalab.storymodengine.common.runtime.SmeLiveOwner
import com.dimalab.storymodengine.common.runtime.SmeLiveSession
import com.dimalab.storymodengine.common.runtime.SmeRuntime
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.PackType
import java.util.Locale

class CutsceneDocument(entry: AssetEntry) : AssetDocument(entry), SmeLiveOwner {

    val container: Boolean = CutsceneCatalog.isContainer(entry.id)

    var file: JsonObject = JsonObject()
        private set

    var editorState: JsonObject = JsonObject()
        private set

    val thumbnails = LinkedHashMap<String, ByteArray>()

    var thumbnailRevision by mutableStateOf(0)
        private set

    var current by mutableStateOf(SmeCutscene.MAIN)
        private set

    var compiled by mutableStateOf<CutsceneDefinition?>(null)
        private set

    var problem by mutableStateOf<String?>(null)
        private set

    var beforeWrite: (() -> Unit)? = null

    val history = DocumentHistory()

    private var committed = JsonObject()
    private var shipped: SmeCutsceneFile? = null
    private var fresh = false

    val root: JsonObject
        get() {
            val cutscenes = SmeCutscene.cutscenes(file)
            cutscenes.get(current)?.takeIf { it.isJsonObject }?.asJsonObject?.let { return it }
            val first = cutscenes.keySet().firstOrNull()
            if (first != null) {
                current = first
                return cutscenes.get(first).asJsonObject
            }
            val created = CutsceneJson.template(CutsceneJson.defaultOrigin())
            cutscenes.add(SmeCutscene.MAIN, created)
            current = SmeCutscene.MAIN
            return created
        }

    val names: List<String> get() = SmeCutscene.names(file)

    val cutsceneId: ResourceLocation get() = SmeCutscene.idOf(entry.id, current)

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
        "Файл" to if (container) ".${SmeCutscene.EXTENSION}" else ".json",
        "Катсцен в файле" to names.size.toString(),
        "Формат" to "v$version",
        "Длина" to String.format(Locale.ROOT, "%.2f с", CutsceneJson.duration(root)),
        "Кадров" to CutsceneJson.shots(root).size.toString(),
        "Источник" to if (inProject) ProjectPack.NAME else "мод/датапак",
    )

    override fun read() {
        val pending = CutsceneDrafts.take(entry.id)
        fresh = pending != null
        thumbnails.clear()
        if (container) {
            val project = CutsceneCatalog.projectContainer(entry.id)
            val loaded = if (project == null) CutsceneCatalog.loadedContainer(entry.id) else null
            if (shipped == null && project == null && loaded != null) shipped = copy(loaded)
            val source = pending?.let { SmeCutsceneFile(it) } ?: project ?: loaded?.let { copy(it) }
                ?: SmeCutsceneFile(SmeCutscene.wrap(SmeCutscene.MAIN, CutsceneJson.template(CutsceneJson.defaultOrigin())))
            file = source.root.deepCopy()
            editorState = source.editor.deepCopy()
            thumbnails.putAll(source.thumbnails)
        } else {
            val project = CutsceneCatalog.projectSource(entry.id)
            val loaded = if (project == null) CutsceneCatalog.loadedSource(entry.id) else null
            if (shipped == null && project == null && loaded != null) shipped = SmeCutsceneFile(SmeCutscene.wrap(SmeCutscene.MAIN, loaded))
            val json = pending?.let { SmeCutscene.resolved(it, SmeCutscene.names(it).firstOrNull() ?: SmeCutscene.MAIN) }
                ?: project ?: loaded ?: CutsceneJson.template(CutsceneJson.defaultOrigin())
            file = SmeCutscene.wrap(SmeCutscene.MAIN, json)
            editorState = JsonObject()
        }
        if (current !in names) current = names.firstOrNull() ?: SmeCutscene.MAIN
        migrateCameraBindings()
        thumbnailRevision++
        committed = file.deepCopy()
        history.reset()
        recompile()
    }

    private fun copy(source: SmeCutsceneFile): SmeCutsceneFile =
        SmeCutsceneFile(source.root.deepCopy(), source.editor.deepCopy(), LinkedHashMap(source.thumbnails), source.dependencies.deepCopy())

    private fun migrateCameraBindings() {
        for (name in names) {
            val cutscene = SmeCutscene.cutscenes(file).get(name)?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            for ((index, shot) in CutsceneJson.shots(cutscene).withIndex()) {
                val block = shot.get("editor")?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val camera = block.get("camera")?.takeIf { it.isJsonPrimitive }?.asString
                if (camera != null) CutsceneJson.child(cutsceneState(name), "cameras").addProperty(index.toString(), camera)
                shot.remove("editor")
            }
        }
    }

    override fun write() {
        beforeWrite?.invoke()
        if (container) {
            ProjectPack.writeDataBytes(entry.id, SmeCutscene.encode(SmeCutsceneFile(file, editorState, thumbnails)))
        } else {
            ProjectPack.writeData(entry.id, root)
        }
        if (fresh) {
            fresh = false
            AssetIndex.invalidate()
        }
        CutsceneThumbnails.invalidate(entry.id)
    }

    fun cutsceneState(name: String = current): JsonObject =
        CutsceneJson.child(CutsceneJson.child(editorState, "cutscenes"), name)

    fun stateChanged() = changed()

    fun thumbnail(name: String = current): ByteArray? = thumbnails[name] ?: thumbnails.values.firstOrNull()

    fun setThumbnail(png: ByteArray) {
        thumbnails[current] = png
        thumbnailRevision++
        changed()
    }

    fun select(name: String) {
        if (name == current || name !in names) return
        current = name
        touch()
        recompile()
    }

    fun addCutscene(): String? {
        if (!container) return null
        var index = names.size + 1
        var name = "part$index"
        while (name in names) name = "part${++index}"
        val origin = CutsceneJson.origin(root)
        SmeCutscene.cutscenes(file).add(name, CutsceneJson.template(origin))
        current = name
        edited()
        return name
    }

    fun renameCutscene(from: String, raw: String): Boolean {
        val to = sanitizeName(raw)
        if (to.isEmpty() || to == from || to in names || from !in names) return false
        val cutscenes = SmeCutscene.cutscenes(file)
        val rebuilt = JsonObject()
        for (name in cutscenes.keySet().toList()) rebuilt.add(if (name == from) to else name, cutscenes.get(name))
        file.add("cutscenes", rebuilt)
        val states = CutsceneJson.child(editorState, "cutscenes")
        states.get(from)?.let {
            states.remove(from)
            states.add(to, it)
        }
        thumbnails.remove(from)?.let { thumbnails[to] = it }
        if (current == from) current = to
        edited()
        return true
    }

    fun removeCutscene(name: String) {
        if (names.size <= 1 || name !in names) return
        SmeCutscene.cutscenes(file).remove(name)
        CutsceneJson.child(editorState, "cutscenes").remove(name)
        thumbnails.remove(name)
        if (current == name) current = names.first()
        edited()
    }

    fun frame(): CutsceneFrame = CutsceneJson.origin(SmeCutscene.resolved(file, current) ?: root).frame()

    fun edited(merge: String? = null) {
        history.record(committed, merge)
        committed = file.deepCopy()
        changed()
        recompile()
        publishLive()
    }

    fun convertToV2() {
        if (version >= 2) return
        SmeCutscene.cutscenes(file).add(current, CutsceneConvert.toV2(root))
        edited()
    }

    fun beginGesture() = history.beginGesture(committed)

    fun endGesture() = history.endGesture(file)

    fun undo(): Boolean {
        val previous = history.undo(file) ?: return false
        replace(previous)
        return true
    }

    fun redo(): Boolean {
        val next = history.redo(file) ?: return false
        replace(next)
        return true
    }

    private fun replace(next: JsonObject) {
        file = next
        if (current !in names) current = names.firstOrNull() ?: SmeCutscene.MAIN
        committed = file.deepCopy()
        changed()
        recompile()
        publishLive()
    }

    private fun recompile() {
        try {
            compiled = CutsceneJsonLoader.parse(cutsceneId, SmeCutscene.resolved(file, current) ?: root)
            problem = null
        } catch (e: Exception) {
            compiled = null
            problem = e.message ?: e.toString()
        }
    }

    private fun publishLive() {
        if (!editable || compiled == null) return
        SmeLiveSession.claim(entry.id, this)
        val payload: Any = if (container) SmeCutsceneFile(file.deepCopy()) else root.deepCopy()
        SmeRuntime.notify(SmeChange(entry.id, PackType.SERVER_DATA, payload = payload, live = true))
    }

    override val liveTitle: String get() = title

    override fun pullFromDisk() {
        load()
    }

    override fun restoreFromDisk() {
        val onDisk: Any? = if (container) {
            CutsceneCatalog.projectContainer(entry.id) ?: shipped
        } else {
            ProjectPack.readData(entry.id) ?: shipped?.let { SmeCutscene.resolved(it.root, SmeCutscene.MAIN) }
        }
        SmeRuntime.notify(SmeChange(entry.id, PackType.SERVER_DATA, payload = onDisk, deleted = onDisk == null))
    }

    companion object {
        fun sanitizeName(raw: String): String =
            raw.trim().lowercase(Locale.ROOT).map { if (it.isLetterOrDigit() || it == '_') it else '_' }.joinToString("").trim('_')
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

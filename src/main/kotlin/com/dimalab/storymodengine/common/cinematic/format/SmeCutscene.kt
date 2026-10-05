package com.dimalab.storymodengine.common.cinematic.format

import com.dimalab.storymodengine.common.format.SmeContainer
import com.dimalab.storymodengine.common.format.SmeContainerException
import com.dimalab.storymodengine.common.format.SmeSection
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import net.minecraft.resources.ResourceLocation

class SmeCutsceneException(message: String) : RuntimeException(message)

class SmeCutsceneFile(
    @JvmField val root: JsonObject,
    @JvmField val editor: JsonObject = JsonObject(),
    @JvmField val thumbnails: Map<String, ByteArray> = emptyMap(),
    @JvmField val dependencies: JsonArray = JsonArray(),
)

class CutsceneDependency(@JvmField val kind: String, @JvmField val id: String, @JvmField val cutscene: String) {
    companion object {
        const val SOUND = "sound"
        const val VFX = "vfx"
        const val POSTFX = "postfx"
        const val VIDEO = "video"
        const val TAKE = "take"
    }
}

object SmeCutscene {

    const val EXTENSION = "smecutscene"
    const val VERSION = 1
    const val FORMAT = "sme:cutscenes"
    const val MAIN = "main"
    const val FOLDER = "storymodengine/cutscenes"

    private val MAGIC = "SMECUT".toByteArray(Charsets.US_ASCII)

    private const val SECTION_STRINGS = 1
    private const val SECTION_TREE = 2
    private const val SECTION_EDITOR = 3
    private const val SECTION_DEPENDENCIES = 4
    private const val SECTION_THUMBNAIL = 5

    @JvmStatic
    fun isContainer(bytes: ByteArray): Boolean = SmeContainer.isContainer(bytes, MAGIC)

    @JvmStatic
    fun isContainerPath(path: String): Boolean = path.endsWith(".$EXTENSION")

    @JvmStatic
    fun encode(file: SmeCutsceneFile): ByteArray {
        val dependencies = JsonArray()
        for (dependency in dependencies(file.root)) {
            val entry = JsonObject()
            entry.addProperty("kind", dependency.kind)
            entry.addProperty("id", dependency.id)
            entry.addProperty("cutscene", dependency.cutscene)
            dependencies.add(entry)
        }
        val trees = SmeContainer.encodeTrees(listOf(file.root, file.editor, dependencies))
        val sections = ArrayList<SmeSection>()
        sections += SmeSection(SECTION_STRINGS, trees.strings)
        sections += SmeSection(SECTION_TREE, trees.trees[0])
        sections += SmeSection(SECTION_EDITOR, trees.trees[1])
        sections += SmeSection(SECTION_DEPENDENCIES, trees.trees[2])
        for ((name, png) in file.thumbnails) sections += SmeSection(SECTION_THUMBNAIL, SmeContainer.namedBlob(name, png))
        return SmeContainer.write(MAGIC, VERSION, sections)
    }

    @JvmStatic
    fun decode(bytes: ByteArray): SmeCutsceneFile {
        try {
            val data = SmeContainer.read(bytes, MAGIC, VERSION, EXTENSION)
            val strings = SmeContainer.readStrings(data.first(SECTION_STRINGS))
            val tree = data.first(SECTION_TREE) ?: throw SmeCutsceneException("the container has no tree section")
            val root = SmeContainer.decodeTree(tree, strings) as? JsonObject
                ?: throw SmeCutsceneException("the tree section is not an object")
            val editor = data.first(SECTION_EDITOR)?.let { SmeContainer.decodeTree(it, strings) as? JsonObject } ?: JsonObject()
            val dependencies = data.first(SECTION_DEPENDENCIES)?.let { SmeContainer.decodeTree(it, strings) as? JsonArray } ?: JsonArray()
            val thumbnails = LinkedHashMap<String, ByteArray>()
            for (payload in data.all(SECTION_THUMBNAIL)) {
                val (name, png) = SmeContainer.readNamedBlob(payload)
                thumbnails[name] = png
            }
            return SmeCutsceneFile(root, editor, thumbnails, dependencies)
        } catch (e: SmeContainerException) {
            throw SmeCutsceneException(e.message ?: "malformed .$EXTENSION container")
        }
    }

    @JvmStatic
    fun wrap(name: String, cutscene: JsonObject): JsonObject {
        val root = JsonObject()
        root.addProperty("format", FORMAT)
        root.addProperty("version", VERSION)
        val cutscenes = JsonObject()
        cutscenes.add(name, cutscene)
        root.add("cutscenes", cutscenes)
        return root
    }

    @JvmStatic
    fun cutscenes(root: JsonObject): JsonObject {
        val existing = root.get("cutscenes")?.takeIf { it.isJsonObject }?.asJsonObject
        if (existing != null) return existing
        val created = JsonObject()
        root.add("cutscenes", created)
        return created
    }

    @JvmStatic
    fun names(root: JsonObject): List<String> =
        root.get("cutscenes")?.takeIf { it.isJsonObject }?.asJsonObject?.keySet()?.toList() ?: emptyList()

    @JvmStatic
    fun baseId(file: ResourceLocation): ResourceLocation =
        ResourceLocation(file.namespace, file.path.removePrefix("$FOLDER/").removeSuffix(".json").removeSuffix(".$EXTENSION"))

    @JvmStatic
    fun idOf(file: ResourceLocation, name: String): ResourceLocation {
        val base = baseId(file)
        return if (name == MAIN) base else ResourceLocation(base.namespace, "${base.path}/$name")
    }

    @JvmStatic
    fun resolved(root: JsonObject, name: String): JsonObject? {
        val cutscene = root.get("cutscenes")?.takeIf { it.isJsonObject }?.asJsonObject
            ?.get(name)?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val shared = root.get("shared")?.takeIf { it.isJsonObject }?.asJsonObject ?: return cutscene
        val copy = cutscene.deepCopy()
        if (!copy.has("origin") && shared.has("origin")) copy.add("origin", shared.get("origin").deepCopy())
        val markers = shared.get("markers")?.takeIf { it.isJsonArray }?.asJsonArray
        if (markers != null && markers.size() > 0) {
            val own = copy.get("markers")?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray().also { copy.add("markers", it) }
            val names = own.mapNotNull { it.takeIf { e -> e.isJsonObject }?.asJsonObject?.get("name")?.asString }.toSet()
            for (marker in markers) {
                val markerName = marker.takeIf { it.isJsonObject }?.asJsonObject?.get("name")?.asString ?: continue
                if (markerName !in names) own.add(marker.deepCopy())
            }
        }
        return copy
    }

    @JvmStatic
    fun entries(file: ResourceLocation, root: JsonObject): Map<ResourceLocation, JsonObject> {
        val result = LinkedHashMap<ResourceLocation, JsonObject>()
        for (name in names(root)) {
            val cutscene = resolved(root, name) ?: continue
            result[idOf(file, name)] = cutscene
        }
        return result
    }

    @JvmStatic
    fun dependencies(root: JsonObject): List<CutsceneDependency> {
        val result = ArrayList<CutsceneDependency>()
        for (name in names(root)) {
            val cutscene = resolved(root, name) ?: continue
            result += dependenciesOf(cutscene, name)
        }
        return result.distinctBy { "${it.kind}|${it.id}|${it.cutscene}" }
    }

    @JvmStatic
    fun dependenciesOf(cutscene: JsonObject, name: String): List<CutsceneDependency> {
        val result = ArrayList<CutsceneDependency>()
        for (sound in array(cutscene, "sounds")) {
            string(sound, "sound")?.let { result += CutsceneDependency(CutsceneDependency.SOUND, it, name) }
        }
        for (cue in array(cutscene, "vfx")) {
            val action = string(cue, "action")?.lowercase() ?: "play"
            if (action == "play") string(cue, "effect")?.let { result += CutsceneDependency(CutsceneDependency.VFX, it, name) }
        }
        for (clip in array(cutscene, "postfx")) {
            string(clip, "preset")?.let { result += CutsceneDependency(CutsceneDependency.POSTFX, it, name) }
        }
        for (clip in array(cutscene, "takes")) {
            string(clip, "take")?.let { result += CutsceneDependency(CutsceneDependency.TAKE, it, name) }
        }
        for (clip in array(cutscene, "videos")) {
            string(clip, "video")?.let { result += CutsceneDependency(CutsceneDependency.VIDEO, it, name) }
        }
        return result
    }

    private fun array(owner: JsonObject, key: String): List<JsonObject> =
        owner.get(key)?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { it.takeIf { e: JsonElement -> e.isJsonObject }?.asJsonObject }
            ?: emptyList()

    private fun string(owner: JsonObject, key: String): String? =
        owner.get(key)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
}

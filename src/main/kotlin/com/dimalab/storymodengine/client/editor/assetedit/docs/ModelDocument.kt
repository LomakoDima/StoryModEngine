package com.dimalab.storymodengine.client.editor.assetedit.docs

import com.dimalab.storymodengine.client.editor.assetedit.AssetDocument
import com.dimalab.storymodengine.client.editor.assetedit.AssetProperty
import com.dimalab.storymodengine.client.editor.assetedit.AssetPropertyType
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.editor.viewport.ModelPreviews
import com.dimalab.storymodengine.common.model.MaterialData
import com.dimalab.storymodengine.common.model.ModelDefinition
import com.dimalab.storymodengine.common.model.ModelLoading
import com.dimalab.storymodengine.common.model.physics.ModelPhysics
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import java.util.IdentityHashMap
import java.util.Locale

class ModelDocument(entry: AssetEntry) : AssetDocument(entry) {

    val modelName: String? = ModelPreviews.modelName(entry.id)

    private var raw = JsonObject()
    var hasSidecar = false
        private set
    var facing = "auto"
        private set
    var renderPath = "auto"
        private set
    var disableCulling = false
        private set
    var animationController = ""
        private set
    var skinMaterial = -1
        private set
    var hitboxExclude = ""
        private set
    var packId = ""
        private set

    private val metaId get() = ModelLoading.metadataIdFor(entry.id)

    override val editable: Boolean get() = error == null && modelName != null
    override val saveHint: String get() = "Метаданные запишутся в ${metaId.path.substringAfterLast('/')} пакета «${ProjectPack.NAME}»"

    fun definition(): ModelDefinition? = modelName?.let { ModelPhysics.resolve(it) }

    override fun read() {
        val manager = Minecraft.getInstance().resourceManager
        packId = manager.getResource(entry.id).map { it.sourcePackId() }.orElse("?")
        val sidecar = manager.getResource(metaId).orElse(null)
        hasSidecar = sidecar != null
        raw = if (sidecar != null) sidecar.open().use { JsonParser.parseReader(it.reader(Charsets.UTF_8)).asJsonObject } else JsonObject()
        facing = raw.get("facing")?.takeIf { !it.isJsonNull }?.asString?.lowercase(Locale.ROOT) ?: "auto"
        renderPath = raw.get("forceRenderPath")?.takeIf { !it.isJsonNull }?.asString?.lowercase(Locale.ROOT) ?: "auto"
        disableCulling = raw.get("disableCulling")?.takeIf { !it.isJsonNull }?.asBoolean ?: false
        animationController = raw.get("animationController")?.takeIf { !it.isJsonNull }?.asString ?: ""
        skinMaterial = raw.get("skinMaterial")?.takeIf { !it.isJsonNull }?.asInt ?: -1
        hitboxExclude = raw.getAsJsonArray("hitboxExcludeNodes")?.joinToString(", ") { it.asString } ?: ""
    }

    override fun write() {
        val json = raw.deepCopy()
        fun put(key: String, value: String?) {
            if (value.isNullOrEmpty()) json.remove(key) else json.addProperty(key, value)
        }
        put("facing", facing.takeIf { it != "auto" })
        put("forceRenderPath", renderPath.takeIf { it != "auto" })
        if (disableCulling) json.addProperty("disableCulling", true) else json.remove("disableCulling")
        put("animationController", animationController.trim())
        if (skinMaterial >= 0) json.addProperty("skinMaterial", skinMaterial) else json.remove("skinMaterial")
        val excluded = hitboxExclude.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (excluded.isEmpty()) json.remove("hitboxExcludeNodes") else json.add("hitboxExcludeNodes", JsonArray().also { array -> excluded.forEach { array.add(it) } })
        ProjectPack.writeJson(metaId, json)
    }

    fun materials(): List<MaterialData> {
        val definition = definition() ?: return emptyList()
        val seen = IdentityHashMap<MaterialData, Boolean>()
        val list = ArrayList<MaterialData>()
        for (node in definition.allNodes()) {
            val mesh = node.mesh() ?: continue
            for (primitive in mesh.primitives()) {
                val material = primitive.material() ?: continue
                if (seen.put(material, true) == null) list += material
            }
        }
        return list
    }

    override fun properties(): List<AssetProperty> {
        val list = ArrayList<AssetProperty>()
        list += AssetProperty("facing", "Ориентация", "Метаданные", AssetPropertyType.CHOICE, { facing }, { facing = it as String; changed() },
            choices = listOf("auto", "gltf", "minecraft"), choiceLabel = { FACING_TITLES[it] ?: it }, compact = true)
        list += AssetProperty("renderPath", "Путь рендера", "Метаданные", AssetPropertyType.CHOICE, { renderPath }, { renderPath = it as String; changed() },
            choices = listOf("auto", "pipeline", "batching"), choiceLabel = { PATH_TITLES[it] ?: it }, compact = true)
        list += AssetProperty("disableCulling", "Без отсечения", "Метаданные", AssetPropertyType.BOOL, { disableCulling }, { disableCulling = it as Boolean; changed() })
        list += AssetProperty("animationController", "Контроллер", "Анимация", AssetPropertyType.STRING, { animationController }, { animationController = it as String; changed() }, hint = "id пресета аниматора, например humanoid")
        list += AssetProperty("skinMaterial", "Материал скина", "Материалы", AssetPropertyType.INT, { skinMaterial }, { skinMaterial = (it as Number).toInt(); changed() }, min = -1.0, max = 255.0, hint = "-1 — по имени «skin»")
        list += AssetProperty("hitboxExclude", "Без хитбокса", "Физика", AssetPropertyType.STRING, { hitboxExclude }, { hitboxExclude = it as String; changed() }, hint = "узлы через запятую")
        return list
    }

    override fun info(): List<Pair<String, String>> {
        val lines = ArrayList<Pair<String, String>>()
        lines += "Модель" to (modelName ?: entry.id.toString())
        val definition = definition()
        if (definition == null) {
            lines += "Статус" to "не загружена"
        } else {
            lines += "Узлов" to definition.allNodes().size.toString()
            lines += "Мешей" to definition.meshCount().toString()
            lines += "Материалов" to materials().size.toString()
            lines += "Анимаций" to definition.animations().size.toString()
            lines += "Скелет" to if (definition.hasSkin()) "да" else "нет"
            lines += "Рендер" to definition.renderPath().name.lowercase(Locale.ROOT)
            val bounds = ModelPhysics.bounds(modelName!!)
            lines += "Габариты" to String.format(Locale.ROOT, "%.2f×%.2f×%.2f", bounds.sizeX(), bounds.sizeY(), bounds.sizeZ())
        }
        lines += ".smemeta" to if (hasSidecar) "есть" else "нет"
        lines += "Пак" to packId
        return lines
    }

    private companion object {
        val FACING_TITLES = mapOf("auto" to "Авто", "gltf" to "glTF (+Z)", "minecraft" to "Minecraft (−Z)")
        val PATH_TITLES = mapOf("auto" to "Авто", "pipeline" to "Pipeline (инстансинг)", "batching" to "Batching")
    }
}

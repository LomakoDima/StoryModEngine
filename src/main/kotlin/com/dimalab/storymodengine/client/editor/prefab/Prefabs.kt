package com.dimalab.storymodengine.client.editor.prefab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.history.EditorHistory
import com.dimalab.storymodengine.client.editor.history.EditorRequests
import com.dimalab.storymodengine.client.editor.history.EditorScene
import com.dimalab.storymodengine.client.editor.history.ExistenceCommand
import com.dimalab.storymodengine.client.editor.viewport.EditorWorldOps
import com.dimalab.storymodengine.client.editor.viewport.PlaceItem
import com.dimalab.storymodengine.common.StoryModEngine
import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.DoubleTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.Tag
import net.minecraft.nbt.TagParser
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.Entity
import net.minecraft.world.phys.Vec3
import java.util.Locale

class PrefabInfo(val id: ResourceLocation, val title: String, val count: Int)

object Prefabs {

    const val CATEGORY = "prefab"
    const val FOLDER = "sme_prefabs"
    const val COLOR = 0xFFB48CF0.toInt()

    var saveDialogOpen by mutableStateOf(false)
    private var cached: List<PrefabInfo>? = null

    fun invalidate() {
        cached = null
    }

    fun placeItem(info: PrefabInfo): PlaceItem = PlaceItem(CATEGORY, info.id.toString(), info.title, "objects", COLOR, "${info.count} объектов")

    fun placeItem(id: ResourceLocation): PlaceItem = placeItem(info(id) ?: PrefabInfo(id, titleOf(id), 0))

    fun titleOf(id: ResourceLocation): String = id.path.substringAfterLast('/').removeSuffix(".json")

    fun all(): List<PrefabInfo> {
        cached?.let { return it }
        val manager = Minecraft.getInstance().resourceManager
        val result = try {
            manager.listResources(FOLDER) { it.path.endsWith(".json") }.keys.sorted().mapNotNull { info(it) }
        } catch (e: Exception) {
            emptyList()
        }
        cached = result
        return result
    }

    fun info(id: ResourceLocation): PrefabInfo? {
        val json = readJson(id) ?: return null
        val title = json.get("name")?.asString ?: titleOf(id)
        return PrefabInfo(id, title, json.getAsJsonArray("entities")?.size() ?: 0)
    }

    private fun readJson(id: ResourceLocation): JsonObject? = try {
        Minecraft.getInstance().resourceManager.getResource(id).orElse(null)?.openAsReader()?.use { JsonParser.parseReader(it).asJsonObject }
    } catch (e: Exception) {
        EngineLog.channel("Editor").warn("Не удалось прочитать префаб {}: {}", id, e.toString())
        null
    }

    fun load(id: ResourceLocation): List<CompoundTag> {
        val array = readJson(id)?.getAsJsonArray("entities") ?: return emptyList()
        return array.mapNotNull { element ->
            try {
                TagParser.parseTag(element.asString)
            } catch (e: Exception) {
                EngineLog.channel("Editor").warn("Префаб {}: пропущен объект — {}", id, e.toString())
                null
            }
        }
    }

    private fun position(tag: CompoundTag): Vec3? {
        val pos = tag.getList("Pos", Tag.TAG_DOUBLE.toInt())
        return if (pos.size == 3) Vec3(pos.getDouble(0), pos.getDouble(1), pos.getDouble(2)) else null
    }

    private fun shift(tag: CompoundTag, offset: Vec3) {
        position(tag)?.let { pos ->
            tag.put("Pos", ListTag().apply {
                add(DoubleTag.valueOf(pos.x + offset.x))
                add(DoubleTag.valueOf(pos.y + offset.y))
                add(DoubleTag.valueOf(pos.z + offset.z))
            })
        }
        val passengers = tag.getList("Passengers", Tag.TAG_COMPOUND.toInt())
        for (i in 0 until passengers.size) shift(passengers.getCompound(i), offset)
    }

    private fun strip(tag: CompoundTag) {
        tag.remove("UUID")
        val passengers = tag.getList("Passengers", Tag.TAG_COMPOUND.toInt())
        for (i in 0 until passengers.size) strip(passengers.getCompound(i))
    }

    fun sanitize(name: String): String {
        val cleaned = name.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_./-]"), "_").trim('_', '/', '.')
        return cleaned.ifEmpty { "prefab" }
    }

    fun saveSelection(name: String, entities: List<Entity> = EditorWorldOps.selectedEntities()) {
        if (entities.isEmpty() || !EditorWorldOps.canEdit()) return
        val title = name.trim().ifEmpty { "Префаб" }
        val id = ResourceLocation(StoryModEngine.MODID, "$FOLDER/${sanitize(name)}.json")
        EditorScene.capture(entities.map { it.uuid }, EditorRequests.newStore(), true) { reply ->
            if (reply.data.isEmpty()) {
                EngineLog.channel("Editor").warn("Префаб «{}»: нечего сохранять", title)
                return@capture
            }
            val positions = reply.data.mapNotNull { position(it) }
            val base = if (positions.isEmpty()) Vec3.ZERO else Vec3(positions.map { it.x }.average(), positions.minOf { it.y }, positions.map { it.z }.average())
            val array = JsonArray()
            for (tag in reply.data) {
                val copy = tag.copy()
                shift(copy, base.scale(-1.0))
                strip(copy)
                array.add(copy.toString())
            }
            val json = JsonObject()
            json.addProperty("name", title)
            json.addProperty("version", 1)
            json.add("entities", array)
            try {
                ProjectPack.writeJson(id, json)
            } catch (e: Exception) {
                EngineLog.channel("Editor").error("Не удалось сохранить префаб «{}»: {}", title, e.toString())
                return@capture
            }
            EngineLog.channel("Editor").success("Префаб «{}» сохранён: {} объектов → {}", title, reply.data.size, id)
            com.dimalab.storymodengine.client.runtime.SmeRuntimeClient.notifyChanged(
                com.dimalab.storymodengine.common.runtime.SmeChange(id, net.minecraft.server.packs.PackType.CLIENT_RESOURCES, ProjectPack.fileFor(id)),
            )
        }
    }

    fun place(id: ResourceLocation, position: Vec3, select: Boolean = true) {
        if (!EditorWorldOps.canEdit()) return
        val tags = load(id)
        if (tags.isEmpty()) {
            EngineLog.channel("Editor").warn("Префаб {} пуст", id)
            return
        }
        val store = EditorRequests.newStore()
        EditorScene.upload(store, tags)
        val title = info(id)?.title ?: titleOf(id)
        EditorScene.restore(store, true, position, true) { reply ->
            if (reply.uuids.isEmpty()) return@restore
            EditorHistory.push(ExistenceCommand("Префаб: $title", reply.uuids, existsAfter = true))
            if (select) EditorScene.selectLater(reply.ids)
        }
    }
}

package com.dimalab.storymodengine.client.editor.assets

import com.dimalab.storymodengine.client.editor.viewport.PlaceItem
import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.client.Minecraft
import net.minecraft.core.Vec3i
import net.minecraft.core.registries.Registries
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.phys.Vec3
import kotlin.math.floor

class WorldContentSnapshot(
    val templates: List<ResourceLocation>,
    val features: List<ResourceLocation>,
    val structures: List<ResourceLocation>,
    val recipeIds: List<ResourceLocation> = emptyList(),
    val scripts: Map<ResourceLocation, String> = emptyMap(),
) {
    val isEmpty: Boolean get() = templates.isEmpty() && features.isEmpty() && structures.isEmpty()

    companion object {
        val EMPTY = WorldContentSnapshot(emptyList(), emptyList(), emptyList(), emptyList())
    }
}

object WorldContent {

    const val CATEGORY = "worldgen"
    const val TEMPLATE = "template"
    const val FEATURE = "feature"
    const val STRUCTURE = "structure"

    private val sizes = HashMap<ResourceLocation, Vec3i?>()

    fun collect(): WorldContentSnapshot {
        val server = Minecraft.getInstance().singleplayerServer ?: return WorldContentSnapshot.EMPTY
        return try {
            val templates = server.structureManager.listTemplates().sorted().toList()
            val access = server.registryAccess()
            val features = access.registryOrThrow(Registries.CONFIGURED_FEATURE).keySet().sortedBy { it.toString() }
            val structures = access.registryOrThrow(Registries.STRUCTURE).keySet().sortedBy { it.toString() }
            val recipes = server.recipeManager.recipes.map { it.id }.sortedBy { it.toString() }
            val scripts = server.resourceManager.listResources(com.dimalab.storymodengine.common.scripting.SmeScripts.DIRECTORY) {
                it.path.endsWith(com.dimalab.storymodengine.common.scripting.SmeScripts.EXTENSION)
            }.mapValues { (_, resource) -> resource.sourcePackId() }
            WorldContentSnapshot(templates, features, structures, recipes, scripts)
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Не удалось прочитать структуры мира: {}", e.toString())
            WorldContentSnapshot.EMPTY
        }
    }

    fun invalidate() {
        sizes.clear()
    }

    fun templateSize(id: ResourceLocation): Vec3i? {
        if (sizes.containsKey(id)) return sizes[id]
        val server = Minecraft.getInstance().singleplayerServer
        val size = try {
            server?.structureManager?.get(id)?.orElse(null)?.size
        } catch (e: Exception) {
            null
        }
        sizes[id] = size
        return size
    }

    fun kindOf(entry: AssetEntry): String? = when (entry.kind) {
        AssetKind.STRUCTURE -> TEMPLATE
        AssetKind.FEATURE -> FEATURE
        AssetKind.WORLD_STRUCTURE -> STRUCTURE
        else -> null
    }

    fun placeItem(entry: AssetEntry): PlaceItem? {
        val kind = kindOf(entry) ?: return null
        val color = when (kind) {
            TEMPLATE -> 0xFFE0B35A.toInt()
            FEATURE -> 0xFF6BD68A.toInt()
            else -> 0xFF8FB8FF.toInt()
        }
        val subtitle = when (kind) {
            TEMPLATE -> templateSize(entry.id)?.let { "${it.x}×${it.y}×${it.z}" } ?: entry.id.namespace
            else -> entry.id.namespace
        }
        return PlaceItem(CATEGORY, "$kind|${entry.id}", entry.name, entry.kind.icon, color, subtitle)
    }

    fun place(preset: String, position: Vec3) {
        val separator = preset.indexOf('|')
        if (separator <= 0) return
        val kind = preset.substring(0, separator)
        val id = preset.substring(separator + 1)
        val connection = Minecraft.getInstance().player?.connection
        if (connection == null) {
            EngineLog.channel("Editor").warn("Нет подключения к миру — структуру разместить нельзя")
            return
        }
        val x = floor(position.x).toInt()
        val y = floor(position.y).toInt()
        val z = floor(position.z).toInt()
        connection.sendCommand("place $kind $id $x $y $z")
    }
}

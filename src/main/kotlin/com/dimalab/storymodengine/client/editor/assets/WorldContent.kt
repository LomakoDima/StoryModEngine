package com.dimalab.storymodengine.client.editor.assets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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

    var wholeStructuresOnly by androidx.compose.runtime.mutableStateOf(true)

    private val PART_ROOTS = setOf("woodland_mansion", "end_city", "bastion")
    private val PART_FOLDERS = setOf(
        "streets", "terminators", "decor", "decays", "villagers", "animals", "mobs", "walls", "roads", "bridge", "bridges",
        "blocks", "connectors", "entrance", "units", "treasure", "hoglin_stable", "ramparts", "pieces", "parts", "jigsaw",
    )
    private val PART_TOKENS = setOf(
        "street", "straight", "crossroad", "corner", "turn", "terminator", "connector", "path", "road", "bridge", "stairs",
        "wall", "roof", "floor", "piece", "spacer", "decor", "decoration", "lamp", "feature", "cage", "tent", "targets", "logs",
        "plate", "platform", "spawn", "golem", "cat", "cows", "horses", "pigs", "sheep", "baby", "unemployed", "nitwit",
        "villager", "bottom", "middle", "carpet", "door", "window", "indoors", "corridor", "pillar",
    )
    private val DIGITS = Regex("\\d+$")

    fun isStructurePart(id: ResourceLocation): Boolean {
        val segments = id.path.split('/')
        if (segments.first() in PART_ROOTS) return true
        if (segments.dropLast(1).any { it in PART_FOLDERS }) return true
        val tokens = segments.last().split('_').map { it.replace(DIGITS, "") }.filter { it.isNotEmpty() }
        if (tokens.size > 1 && tokens.last() == "top") return true
        return tokens.any { it in PART_TOKENS }
    }

    fun hiddenStructure(entry: AssetEntry): Boolean =
        wholeStructuresOnly && entry.kind == AssetKind.STRUCTURE && isStructurePart(entry.id)

    private val partFolders = HashMap<String, Boolean>()
    private var partFoldersFor: Any? = null

    fun onlyParts(folder: AssetFolder, snapshot: Any): Boolean {
        if (partFoldersFor !== snapshot) {
            partFoldersFor = snapshot
            partFolders.clear()
        }
        return partFolders.getOrPut(folder.key) {
            val structures = folder.assets.filter { it.kind == AssetKind.STRUCTURE }
            val hasStructures = structures.isNotEmpty() || folder.folders.isNotEmpty()
            hasStructures && folder.assets.all { it.kind == AssetKind.STRUCTURE && isStructurePart(it.id) } &&
                folder.folders.values.all { onlyParts(it, snapshot) }
        }
    }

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
        com.dimalab.storymodengine.client.editor.viewport.StructureGhost.invalidate()
    }

    fun templateId(preset: String): ResourceLocation? =
        if (preset.startsWith("$TEMPLATE|")) ResourceLocation.tryParse(preset.substring(TEMPLATE.length + 1)) else null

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

    fun place(
        preset: String,
        position: Vec3,
        rotation: net.minecraft.world.level.block.Rotation = net.minecraft.world.level.block.Rotation.NONE,
        mirror: net.minecraft.world.level.block.Mirror = net.minecraft.world.level.block.Mirror.NONE,
    ) {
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
        val template = templateId(preset)
        val size = template?.let { templateSize(it) }
        if (template != null && size != null) {
            val origin = com.dimalab.storymodengine.client.editor.viewport.StructureGhost
                .layout(size, net.minecraft.core.BlockPos(x, y, z), rotation, mirror).origin
            connection.sendCommand("place template $id ${origin.x} ${origin.y} ${origin.z} ${rotation.serializedName} ${mirror.serializedName}")
            return
        }
        connection.sendCommand("place $kind $id $x $y $z")
    }
}

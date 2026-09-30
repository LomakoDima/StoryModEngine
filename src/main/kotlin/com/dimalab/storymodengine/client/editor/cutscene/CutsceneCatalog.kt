package com.dimalab.storymodengine.client.editor.cutscene

import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.editor.assets.AssetFolder
import com.dimalab.storymodengine.client.editor.assets.AssetKind
import com.dimalab.storymodengine.client.editor.assets.AssetSource
import com.dimalab.storymodengine.common.StoryModEngine
import com.dimalab.storymodengine.common.cinematic.format.SmeCutscene
import com.dimalab.storymodengine.common.cinematic.format.SmeCutsceneFile
import com.dimalab.storymodengine.common.cinematic.json.CutsceneSources
import com.google.gson.JsonObject
import net.minecraft.resources.ResourceLocation

object CutsceneCatalog {

    const val FOLDER = SmeCutscene.FOLDER

    private val EXTENSIONS = listOf(".json", ".${SmeCutscene.EXTENSION}")

    fun fileId(cutscene: ResourceLocation): ResourceLocation =
        ResourceLocation(cutscene.namespace, "$FOLDER/${cutscene.path}.${SmeCutscene.EXTENSION}")

    fun jsonFileId(cutscene: ResourceLocation): ResourceLocation =
        ResourceLocation(cutscene.namespace, "$FOLDER/${cutscene.path}.json")

    fun isContainer(file: ResourceLocation): Boolean = SmeCutscene.isContainerPath(file.path)

    fun cutsceneId(file: ResourceLocation): ResourceLocation = SmeCutscene.baseId(file)

    fun entry(file: ResourceLocation, folderKey: String = "cutscenes/${file.namespace}"): AssetEntry {
        val inProject = ProjectPack.containsData(file)
        return AssetEntry(
            file,
            AssetKind.CUTSCENE,
            if (inProject) AssetSource.RESOURCE_PACK else sourceOf(file.namespace),
            if (inProject) ProjectPack.ID else "",
            cutsceneId(file).path + if (isContainer(file)) "" else " (json)",
            folderKey,
        )
    }

    fun entries(root: AssetFolder): List<AssetEntry> {
        val result = ArrayList<AssetEntry>()
        val files = LinkedHashSet<ResourceLocation>()
        files += ProjectPack.listData(FOLDER, EXTENSIONS).sortedBy { it.toString() }
        files += CutsceneSources.files().keys.sortedBy { it.toString() }
        val covered = files.flatMap { CutsceneSources.idsOf(it) }.toSet()
        for (cutscene in CutsceneSources.all().keys.sortedBy { it.toString() }) {
            if (cutscene in covered) continue
            if (files.any { cutsceneId(it) == cutscene }) continue
            files += jsonFileId(cutscene)
        }
        val shadowed = files.filter { !isContainer(it) && fileId(cutsceneId(it)) in files }.toSet()
        for (file in files) {
            if (file in shadowed) continue
            val folder = root.child(file.namespace, "folder")
            val entry = entry(file, folder.key)
            folder.assets += entry
            result += entry
        }
        return result
    }

    fun projectContainer(file: ResourceLocation): SmeCutsceneFile? {
        val bytes = ProjectPack.readDataBytes(file) ?: return null
        return try {
            if (SmeCutscene.isContainer(bytes)) SmeCutscene.decode(bytes) else null
        } catch (e: Exception) {
            null
        }
    }

    fun projectSource(file: ResourceLocation): JsonObject? = ProjectPack.readData(file)

    fun loadedContainer(file: ResourceLocation): SmeCutsceneFile? = CutsceneSources.container(file)

    fun loadedSource(file: ResourceLocation): JsonObject? = CutsceneSources.get(cutsceneId(file))?.deepCopy()

    fun exists(cutscene: ResourceLocation): Boolean =
        ProjectPack.containsData(fileId(cutscene)) || ProjectPack.containsData(jsonFileId(cutscene)) ||
            CutsceneSources.get(cutscene) != null

    private fun sourceOf(namespace: String): AssetSource = when (namespace) {
        StoryModEngine.MODID -> AssetSource.SME
        "minecraft" -> AssetSource.MINECRAFT
        else -> AssetSource.MODS
    }
}

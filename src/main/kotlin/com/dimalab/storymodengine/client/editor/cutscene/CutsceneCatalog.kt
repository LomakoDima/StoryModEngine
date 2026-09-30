package com.dimalab.storymodengine.client.editor.cutscene

import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.editor.assets.AssetFolder
import com.dimalab.storymodengine.client.editor.assets.AssetKind
import com.dimalab.storymodengine.client.editor.assets.AssetSource
import com.dimalab.storymodengine.common.StoryModEngine
import com.dimalab.storymodengine.common.cinematic.json.CutsceneSources
import com.google.gson.JsonObject
import net.minecraft.resources.ResourceLocation

object CutsceneCatalog {

    const val FOLDER = "storymodengine/cutscenes"

    fun fileId(cutscene: ResourceLocation): ResourceLocation =
        ResourceLocation(cutscene.namespace, "$FOLDER/${cutscene.path}.json")

    fun cutsceneId(file: ResourceLocation): ResourceLocation =
        ResourceLocation(file.namespace, file.path.removePrefix("$FOLDER/").removeSuffix(".json"))

    fun entry(file: ResourceLocation, folderKey: String = "cutscenes/${file.namespace}"): AssetEntry {
        val inProject = ProjectPack.containsData(file)
        return AssetEntry(
            file,
            AssetKind.CUTSCENE,
            if (inProject) AssetSource.RESOURCE_PACK else sourceOf(file.namespace),
            if (inProject) ProjectPack.ID else "",
            cutsceneId(file).path,
            folderKey,
        )
    }

    fun entries(root: AssetFolder): List<AssetEntry> {
        val result = ArrayList<AssetEntry>()
        val seen = HashSet<ResourceLocation>()
        for (file in ProjectPack.listData(FOLDER).sortedBy { it.toString() }) {
            if (!seen.add(file)) continue
            val folder = root.child(file.namespace, "folder")
            val entry = entry(file, folder.key)
            folder.assets += entry
            result += entry
        }
        for (cutscene in CutsceneSources.all().keys.sortedBy { it.toString() }) {
            val file = fileId(cutscene)
            if (!seen.add(file)) continue
            val folder = root.child(file.namespace, "folder")
            val entry = entry(file, folder.key)
            folder.assets += entry
            result += entry
        }
        return result
    }

    fun projectSource(file: ResourceLocation): JsonObject? = ProjectPack.readData(file)

    fun loadedSource(file: ResourceLocation): JsonObject? = CutsceneSources.get(cutsceneId(file))?.deepCopy()

    fun exists(cutscene: ResourceLocation): Boolean {
        val file = fileId(cutscene)
        return ProjectPack.containsData(file) || CutsceneSources.get(cutscene) != null
    }

    private fun sourceOf(namespace: String): AssetSource = when (namespace) {
        StoryModEngine.MODID -> AssetSource.SME
        "minecraft" -> AssetSource.MINECRAFT
        else -> AssetSource.MODS
    }
}

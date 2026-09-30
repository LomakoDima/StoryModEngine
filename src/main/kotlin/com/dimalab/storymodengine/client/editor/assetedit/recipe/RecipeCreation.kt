package com.dimalab.storymodengine.client.editor.assetedit.recipe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.editor.assets.AssetKind
import com.dimalab.storymodengine.client.editor.assets.AssetSource
import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.resources.ResourceLocation
import java.util.Locale

object RecipeCreation {

    var dialogOpen by mutableStateOf(false)
    var name by mutableStateOf("")
    var type by mutableStateOf(RecipeType.CRAFTING_SHAPED)
    var namespace by mutableStateOf("")
    var allCooking by mutableStateOf(false)

    fun open() {
        name = ""
        type = RecipeType.CRAFTING_SHAPED
        namespace = com.dimalab.storymodengine.client.editor.settings.EditorSettings.projectNamespace
        allCooking = false
        dialogOpen = true
    }

    fun sanitizeNamespace(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.ROOT).filter { it.isLetterOrDigit() || it == '_' || it == '.' || it == '-' }
        return cleaned.ifEmpty { com.dimalab.storymodengine.client.editor.settings.EditorSettings.projectNamespace }
    }

    fun sanitize(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.ROOT)
            .map { if (it.isLetterOrDigit() || it == '_' || it == '/') it else '_' }
            .joinToString("")
        return cleaned.trim('_', '/').ifEmpty { "recipe" }
    }

    fun fileId(recipeName: String): ResourceLocation =
        ResourceLocation(sanitizeNamespace(namespace), "recipes/$recipeName.json")

    fun create() {
        val recipeName = sanitize(name)
        val space = sanitizeNamespace(namespace)
        val targets = if (allCooking && type.station == RecipeStation.COOKING) {
            listOf(
                RecipeType.SMELTING to recipeName,
                RecipeType.BLASTING to recipeName + "_from_blasting",
                RecipeType.SMOKING to recipeName + "_from_smoking",
                RecipeType.CAMPFIRE_COOKING to recipeName + "_from_campfire",
            )
        } else {
            listOf(type to recipeName)
        }
        var first: AssetEntry? = null
        for ((kind, fileName) in targets) {
            val id = ResourceLocation(space, "recipes/$fileName.json")
            if (ProjectPack.containsData(id) || RecipeDrafts.contains(id)) {
                com.dimalab.storymodengine.client.editor.ui.EditorNotifications.error(
                    "Не создано", "Рецепт $id уже есть",
                )
                return
            }
            RecipeDrafts.put(id, RecipeSpec.template(kind))
            EngineLog.channel("Editor").info("Черновик рецепта {} — запишется при первом сохранении", id)
            val entry = AssetEntry(id, AssetKind.RECIPE, AssetSource.RESOURCE_PACK, ProjectPack.ID, "$fileName.json", "recipes/$space")
            if (first == null) first = entry else RecipeWorkspace.add(entry)
        }
        dialogOpen = false
        first?.let { EditorDocuments.openEditor(it) }
    }
}

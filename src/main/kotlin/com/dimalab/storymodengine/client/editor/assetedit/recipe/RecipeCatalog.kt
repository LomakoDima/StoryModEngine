package com.dimalab.storymodengine.client.editor.assetedit.recipe

import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.client.editor.assets.AssetKind
import com.dimalab.storymodengine.client.editor.assets.AssetSource
import com.dimalab.storymodengine.client.editor.settings.EditorSettings
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation

object RecipeCatalog {

    fun loadedIds(): List<ResourceLocation> {
        val server = Minecraft.getInstance().singleplayerServer ?: return emptyList()
        return server.recipeManager.recipes.map { it.id }.sortedBy { it.toString() }
    }

    fun sourceOf(recipeId: ResourceLocation): JsonObject? {
        val server = Minecraft.getInstance().singleplayerServer ?: return null
        val file = ResourceLocation(recipeId.namespace, "recipes/" + recipeId.path + ".json")
        val resource = server.resourceManager.getResource(file).orElse(null) ?: return null
        return try {
            resource.open().use { JsonParser.parseString(String(it.readAllBytes(), Charsets.UTF_8)).asJsonObject }
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Не удалось прочитать рецепт {}: {}", file, e.toString())
            null
        }
    }

    fun recipeIdOf(fileOrRecipe: ResourceLocation): ResourceLocation =
        if (fileOrRecipe.path.startsWith("recipes/")) {
            ResourceLocation(fileOrRecipe.namespace, fileOrRecipe.path.removePrefix("recipes/").removeSuffix(".json"))
        } else {
            fileOrRecipe
        }

    fun copyToProject(recipeId: ResourceLocation) {
        val json = sourceOf(recipeId)
        if (json == null) {
            EditorNotifications.error("Не удалось скопировать", "Исходный JSON рецепта $recipeId не найден")
            return
        }
        val space = EditorSettings.projectNamespace
        val name = uniqueName(space, recipeId.path.substringAfterLast('/'))
        val id = ResourceLocation(space, "recipes/$name.json")
        ProjectPack.writeData(id, json)
        AssetIndex.invalidate()
        AssetIndex.ensureBuilt()
        val entry = AssetEntry(id, AssetKind.RECIPE, AssetSource.RESOURCE_PACK, ProjectPack.ID, "$name.json", "recipes/$space")
        EditorDocuments.openEditor(entry)
        EditorNotifications.success("Скопировано", "$recipeId → $id")
    }

    fun duplicateFile(id: ResourceLocation) {
        val json = ProjectPack.readData(id) ?: return
        val space = id.namespace
        val name = uniqueName(space, id.path.removePrefix("recipes/").removeSuffix(".json"))
        val next = ResourceLocation(space, "recipes/$name.json")
        store(next, json, broken(json))
        EditorDocuments.openEditor(AssetEntry(next, AssetKind.RECIPE, AssetSource.RESOURCE_PACK, ProjectPack.ID, "$name.json", "recipes/$space"))
    }

    fun duplicate(key: String?) {
        val document = key?.let { RecipeWorkspace.document(it) } ?: return
        val space = document.entry.id.namespace
        val base = document.entry.id.path.removePrefix("recipes/").removeSuffix(".json")
        val name = uniqueName(space, base)
        val id = ResourceLocation(space, "recipes/$name.json")
        store(id, document.root.deepCopy(), document.draft || RecipeValidation.fatal(document.problems))
        RecipeWorkspace.add(AssetEntry(id, AssetKind.RECIPE, AssetSource.RESOURCE_PACK, ProjectPack.ID, "$name.json", "recipes/$space"))
    }

    private fun broken(json: JsonObject): Boolean = RecipeValidation.fatal(RecipeValidation.check(RecipeSpec(json)))

    private fun store(id: ResourceLocation, json: JsonObject, asDraft: Boolean) {
        if (asDraft) {
            RecipeDrafts.put(id, json)
            return
        }
        ProjectPack.writeData(id, json)
        AssetIndex.invalidate()
        AssetIndex.ensureBuilt()
    }

    fun delete(id: ResourceLocation) {
        ProjectPack.deleteData(id)
        ProjectPack.deleteData(RecipeAdvancement.fileId(id))
        RecipeWorkspace.remove(keyOf(id))
        AssetIndex.invalidate()
        AssetIndex.ensureBuilt()
        com.dimalab.storymodengine.common.runtime.SmeRuntime.notify(
            com.dimalab.storymodengine.common.runtime.SmeChange(
                id,
                net.minecraft.server.packs.PackType.SERVER_DATA,
                deleted = true,
            ),
        )
        EditorNotifications.success("Удалено", id.toString())
    }

    fun rename(id: ResourceLocation, rawName: String) {
        val name = RecipeCreation.sanitize(rawName)
        val next = ResourceLocation(id.namespace, "recipes/$name.json")
        if (next == id) return
        val json = ProjectPack.readData(id)
        if (json == null) {
            EditorNotifications.error("Не удалось переименовать", "Файл $id не найден")
            return
        }
        ProjectPack.writeData(next, json)
        val advancement = ProjectPack.readData(RecipeAdvancement.fileId(id))
        if (advancement != null) {
            ProjectPack.writeData(RecipeAdvancement.fileId(next), RecipeAdvancement.build(next, RecipeSpec(json)))
        }
        delete(id)
        AssetIndex.invalidate()
        AssetIndex.ensureBuilt()
        EditorNotifications.success("Переименовано", "$id → $next")
    }

    private fun keyOf(id: ResourceLocation): String = AssetKind.RECIPE.name + "|" + id

    private fun taken(id: ResourceLocation): Boolean = ProjectPack.containsData(id) || RecipeDrafts.contains(id)

    private fun uniqueName(space: String, base: String): String {
        val clean = RecipeCreation.sanitize(base)
        if (!taken(ResourceLocation(space, "recipes/$clean.json"))) return clean
        var index = 2
        while (taken(ResourceLocation(space, "recipes/${clean}_$index.json"))) index++
        return "${clean}_$index"
    }
}

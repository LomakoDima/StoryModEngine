package com.dimalab.storymodengine.client.editor.assets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxCreation
import com.dimalab.storymodengine.client.editor.prefab.Prefabs
import com.dimalab.storymodengine.client.editor.viewport.EditorWorldOps
import com.dimalab.storymodengine.client.ui.UiMenuBuilder
import com.dimalab.storymodengine.common.StoryModEngine
import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.mojang.blaze3d.platform.NativeImage
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import java.nio.file.Files
import java.util.Locale

object ContentCreation {

    private const val DEFAULT_TEXTURE_FOLDER = "storymodengine/textures/imported"
    private const val SOUNDS_NAMESPACE = StoryModEngine.MODID

    val textureSizes = listOf(16, 32, 64, 128, 256)

    var folderDialogOpen by mutableStateOf(false)
    var folderName by mutableStateOf("")
    private var folderParent = ""

    var textureDialogOpen by mutableStateOf(false)
    var textureName by mutableStateOf("")
    var textureSize by mutableStateOf(32)
    private var textureFolder = DEFAULT_TEXTURE_FOLDER

    var soundDialogOpen by mutableStateOf(false)
    var soundName by mutableStateOf("")
    var soundFile by mutableStateOf("")

    fun canCreateFolder(folderKey: String): Boolean = AssetIndex.namespacePath(folderKey) != null

    fun openFolder(folderKey: String) {
        folderParent = AssetIndex.namespacePath(folderKey) ?: return
        folderName = ""
        folderDialogOpen = true
    }

    fun openTexture(folderKey: String) {
        textureFolder = AssetIndex.namespacePath(folderKey) ?: DEFAULT_TEXTURE_FOLDER
        textureName = ""
        textureSize = 32
        textureDialogOpen = true
    }

    fun openSound(selected: AssetEntry?) {
        soundName = ""
        soundFile = if (selected != null && selected.kind == AssetKind.SOUND_FILE) selected.id.toString() else ""
        soundDialogOpen = true
    }

    fun soundSuggestions(query: String): List<String> {
        val snapshot = AssetIndex.snapshot ?: return emptyList()
        val needle = query.trim().lowercase(Locale.ROOT)
        return snapshot.all.asSequence()
            .filter { it.kind == AssetKind.SOUND_FILE }
            .map { it.id.toString() }
            .filter { needle.isEmpty() || it.contains(needle) }
            .take(8)
            .toList()
    }

    fun createFolder() {
        val name = sanitize(folderName)
        val parent = folderParent
        if (parent.isBlank()) return
        val path = "$parent/$name"
        try {
            val directory = ProjectPack.ensure().resolve("assets").resolve(path.replace('/', java.io.File.separatorChar))
            Files.createDirectories(directory)
        } catch (e: Exception) {
            EngineLog.channel("Editor").error("Не удалось создать папку $path", e)
            return
        }
        AssetIndex.rememberProjectFolder(path)
        folderDialogOpen = false
        AssetIndex.invalidate()
        AssetIndex.ensureBuilt()
        ContentBrowserNavigation.go("ns:$path")
        EngineLog.channel("Editor").success("Создана папка {}", path)
    }

    fun createTexture() {
        val name = sanitize(textureName)
        val id = fileIn(textureFolder, "$name.png") ?: return
        val size = textureSize.coerceIn(1, 1024)
        try {
            val file = ProjectPack.fileFor(id)
            Files.createDirectories(file.parent)
            NativeImage(size, size, true).use { image ->
                image.fillRect(0, 0, size, size, 0)
                image.writeToFile(file)
            }
        } catch (e: Exception) {
            EngineLog.channel("Editor").error("Не удалось создать текстуру $id", e)
            return
        }
        textureDialogOpen = false
        val folderKey = "ns:$textureFolder"
        EngineLog.channel("Editor").success("Создана текстура {}", id)
        com.dimalab.storymodengine.client.runtime.SmeRuntimeClient.notifyChanged(
            com.dimalab.storymodengine.common.runtime.SmeChange(id, net.minecraft.server.packs.PackType.CLIENT_RESOURCES, ProjectPack.fileFor(id)),
        )
        AssetIndex.invalidate()
        AssetIndex.ensureBuilt()
        EditorDocuments.openEditor(AssetEntry(id, AssetKind.TEXTURE, AssetSource.RESOURCE_PACK, ProjectPack.ID, "$name.png", folderKey))
    }

    fun createSound() {
        val event = sanitizeEvent(soundName)
        val file = ResourceLocation.tryParse(soundFile.trim())
        if (file == null) {
            EngineLog.channel("Editor").warn("Не указан звуковой файл")
            return
        }
        val reference = "${file.namespace}:${file.path.removePrefix("sounds/").removeSuffix(".ogg")}"
        val id = ResourceLocation(SOUNDS_NAMESPACE, "sounds.json")
        try {
            val root = ProjectPack.readJson(id) ?: readShipped(id) ?: JsonObject()
            val definition = JsonObject()
            val sounds = JsonArray()
            sounds.add(reference)
            definition.add("sounds", sounds)
            root.add(event, definition)
            ProjectPack.writeJson(id, root)
        } catch (e: Exception) {
            EngineLog.channel("Editor").error("Не удалось создать звуковое событие $event", e)
            return
        }
        soundDialogOpen = false
        val eventId = ResourceLocation(SOUNDS_NAMESPACE, event)
        EngineLog.channel("Editor").success("Создано звуковое событие {}", eventId)
        com.dimalab.storymodengine.client.runtime.SmeRuntimeClient.notifyChanged(
            com.dimalab.storymodengine.common.runtime.SmeChange(id, net.minecraft.server.packs.PackType.CLIENT_RESOURCES, ProjectPack.fileFor(id)),
        )
        AssetIndex.invalidate()
        AssetIndex.ensureBuilt()
        EditorDocuments.openEditor(AssetEntry(eventId, AssetKind.SOUND_EVENT, AssetSource.SME, ProjectPack.ID, event, "sound_events/$SOUNDS_NAMESPACE"))
    }

    private fun readShipped(id: ResourceLocation): JsonObject? = try {
        Minecraft.getInstance().resourceManager.getResource(id).orElse(null)
            ?.open()?.use { JsonParser.parseReader(it.reader(Charsets.UTF_8)).asJsonObject }
    } catch (e: Exception) {
        null
    }

    private fun fileIn(folderPath: String, fileName: String): ResourceLocation? {
        val parts = folderPath.split('/').filter { it.isNotEmpty() }
        if (parts.size < 2) return null
        return ResourceLocation(parts[0], parts.drop(1).joinToString("/") + "/" + fileName)
    }

    private fun sanitize(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.ROOT).map { if (it.isLetterOrDigit() || it == '_') it else '_' }.joinToString("")
        return cleaned.trim('_').ifEmpty { "new" }
    }

    private fun sanitizeEvent(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.ROOT).map { if (it.isLetterOrDigit() || it == '_' || it == '.') it else '.' }.joinToString("")
        return cleaned.trim('.').ifEmpty { "event" }
    }
}

fun openCreativeTabs(createTab: Boolean) {
    val entry = com.dimalab.storymodengine.client.editor.assetedit.docs.CreativeTabsDocument.entry(
        com.dimalab.storymodengine.client.editor.settings.EditorSettings.projectNamespace,
    )
    com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments.openEditor(entry)
    if (!createTab) return
    val document = com.dimalab.storymodengine.client.editor.assetedit.AssetDocuments.acquire(entry)
    (document as? com.dimalab.storymodengine.client.editor.assetedit.docs.CreativeTabsDocument)?.createTab()
    com.dimalab.storymodengine.client.editor.assetedit.AssetDocuments.release(entry.key)
}

fun UiMenuBuilder.contentAddEntries(folderKey: String, selected: AssetEntry?) {
    item("Импортировать файлы…", image = "import") { AssetImport.openPackFolder() }
    item("Открыть папку ресурспака", image = "folder") { AssetImport.openPackFolder() }
    separator()
    item("Новая папка", image = "folder", enabled = ContentCreation.canCreateFolder(folderKey)) { ContentCreation.openFolder(folderKey) }
    item("VFX-эффект…", image = "star_filled") { VfxCreation.open() }
    item("Предмет…", image = "item") { ItemCreation.open() }
    item("NPC…", image = "npc") { NpcCreation.open() }
    item("Вкладка креатива…", image = "grid_view") { openCreativeTabs(createTab = true) }
    item("Сценарий…", image = "script") { ScriptCreation.open() }
    item("Катсцена…", image = "sequencer") { com.dimalab.storymodengine.client.editor.cutscene.CutsceneCreation.open() }
    item("Рецепт…", image = "grid") { com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeCreation.open() }
    item("Текстура…", image = "texture") { ContentCreation.openTexture(folderKey) }
    item("Звуковое событие…", image = "sound_event") { ContentCreation.openSound(selected) }
    item("Префаб из выделения…", image = "objects", enabled = EditorWorldOps.selectedEntities().isNotEmpty()) {
        Prefabs.saveDialogOpen = true
    }
}

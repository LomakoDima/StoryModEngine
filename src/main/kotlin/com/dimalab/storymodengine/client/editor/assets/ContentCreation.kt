package com.dimalab.storymodengine.client.editor.assets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxCreation
import com.dimalab.storymodengine.client.editor.prefab.Prefabs
import com.dimalab.storymodengine.client.editor.viewport.EditorWorldOps
import com.dimalab.storymodengine.client.ui.UiMenuBuilder
import com.dimalab.storymodengine.common.logging.EngineLog
import java.nio.file.Files
import java.util.Locale

object ContentCreation {

    var folderDialogOpen by mutableStateOf(false)
    var folderName by mutableStateOf("")
    private var folderParent = ""

    fun canCreateFolder(folderKey: String): Boolean = AssetIndex.namespacePath(folderKey) != null

    fun openFolder(folderKey: String) {
        folderParent = AssetIndex.namespacePath(folderKey) ?: return
        folderName = ""
        folderDialogOpen = true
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

    private fun sanitize(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.ROOT).map { if (it.isLetterOrDigit() || it == '_') it else '_' }.joinToString("")
        return cleaned.trim('_').ifEmpty { "new" }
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
    item("Префаб из выделения…", image = "objects", enabled = EditorWorldOps.selectedEntities().isNotEmpty()) {
        Prefabs.saveDialogOpen = true
    }
}

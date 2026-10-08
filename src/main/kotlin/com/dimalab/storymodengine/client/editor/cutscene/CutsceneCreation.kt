package com.dimalab.storymodengine.client.editor.cutscene

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dialog
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiDialogSize
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.autoFocus
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.common.StoryModEngine
import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.resources.ResourceLocation
import java.util.Locale

object CutsceneCreation {

    var dialogOpen by mutableStateOf(false)
    var name by mutableStateOf("")
    var namespace by mutableStateOf(StoryModEngine.MODID)

    var renaming by mutableStateOf<String?>(null)
    var renameText by mutableStateOf("")

    fun open() {
        name = ""
        dialogOpen = true
    }

    fun openRename(target: String) {
        renaming = target
        renameText = target
    }

    fun applyRename() {
        val from = renaming ?: return
        if (CutsceneEditing.renameCutscene(from, renameText)) {
            renaming = null
        } else {
            EditorNotifications.error("Не переименовано", "Имя пустое или уже занято в этом файле")
        }
    }

    fun sanitize(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.ROOT).map { if (it.isLetterOrDigit() || it == '_' || it == '/') it else '_' }.joinToString("")
        return cleaned.trim('_', '/').ifEmpty { "cutscene" }
    }

    fun sanitizeNamespace(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.ROOT).filter { it.isLetterOrDigit() || it == '_' || it == '-' || it == '.' }
        return cleaned.ifEmpty { StoryModEngine.MODID }
    }

    fun create() {
        val id = ResourceLocation(sanitizeNamespace(namespace), sanitize(name))
        if (CutsceneCatalog.exists(id)) {
            EditorNotifications.error("Уже есть", "Катсцена $id уже существует")
            return
        }
        val file = CutsceneCatalog.fileId(id)
        CutsceneDrafts.put(
            file,
            com.dimalab.storymodengine.common.cinematic.format.SmeCutscene.wrap(
                com.dimalab.storymodengine.common.cinematic.format.SmeCutscene.MAIN,
                CutsceneJson.template(CutsceneJson.defaultOrigin()),
            ),
        )
        dialogOpen = false
        EngineLog.channel("Editor").success("Создана катсцена {} (не сохранена)", id)
        CutsceneEditing.open(CutsceneCatalog.entry(file))
        AssetIndex.invalidate()
    }
}

@Composable
fun CutsceneDialogs() {
    val colors = LocalUiTheme.current.colors
    RenderVideoDialog()
    ReplayDialogs()
    val creation = CutsceneCreation
    Dialog(
        open = creation.dialogOpen,
        onDismiss = { creation.dialogOpen = false },
        onConfirm = { creation.create() },
        title = "Новая катсцена",
        confirmText = "Создать",
        size = UiDialogSize.MEDIUM,
    ) {
        Column(modifier = Modifier.gap(UiSpacing.SM).width(UiLength.Percent(100f))) {
            TextField(
                creation.name,
                { creation.name = it },
                placeholder = "Имя катсцены, например intro_flyover",
                onSubmit = { creation.create() },
                modifier = Modifier.width(UiLength.Percent(100f)).autoFocus(),
            )
            Text("Пространство имён", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            TextField(
                creation.namespace,
                { creation.namespace = it },
                placeholder = StoryModEngine.MODID,
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            Text(
                "Файл: data/${creation.sanitizeNamespace(creation.namespace)}/${CutsceneCatalog.FOLDER}/" +
                    "${creation.sanitize(creation.name.ifBlank { "cutscene" })}.${com.dimalab.storymodengine.common.cinematic.format.SmeCutscene.EXTENSION} в SME Project. " +
                    "Начало координат — блок под игроком.",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
    }
    Dialog(
        open = creation.renaming != null,
        onDismiss = { creation.renaming = null },
        onConfirm = { creation.applyRename() },
        title = "Переименовать катсцену",
        confirmText = "Переименовать",
        size = UiDialogSize.SMALL,
    ) {
        Column(modifier = Modifier.gap(UiSpacing.SM).width(UiLength.Percent(100f))) {
            TextField(
                creation.renameText,
                { creation.renameText = it },
                onSubmit = { creation.applyRename() },
                modifier = Modifier.width(UiLength.Percent(100f)).autoFocus(),
            )
            Text(
                "«${com.dimalab.storymodengine.common.cinematic.format.SmeCutscene.MAIN}» вызывается по имени файла, остальные — как <файл>/<имя>.",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
    }
    val pending = CutsceneEditing.document
    Dialog(
        open = CutsceneEditing.closePending && pending != null,
        onDismiss = { CutsceneEditing.cancelClose() },
        onConfirm = { CutsceneEditing.resolveClose(true) },
        title = "Сохранить катсцену?",
        confirmText = "Сохранить",
        cancelText = "Отмена",
        size = UiDialogSize.SMALL,
    ) {
        Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.SM)) {
            Text("«${pending?.title.orEmpty()}» изменена.", modifier = Modifier.textStyle(UiTextRole.BODY, colors.text))
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.SM).alignItems(UiAlign.END, UiAlign.CENTER)) {
                Button("Не сохранять", onClick = { CutsceneEditing.resolveClose(false) }, variant = UiButtonVariant.GHOST)
            }
        }
    }
}

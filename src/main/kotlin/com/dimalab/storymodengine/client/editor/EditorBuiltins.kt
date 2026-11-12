package com.dimalab.storymodengine.client.editor

import com.dimalab.storymodengine.client.editor.dock.DockTabs
import com.dimalab.storymodengine.client.editor.dock.DockSide
import com.dimalab.storymodengine.client.editor.dock.EditorLayout
import com.dimalab.storymodengine.client.editor.dock.EditorPanel
import com.dimalab.storymodengine.client.editor.dock.EditorPanels
import com.dimalab.storymodengine.client.editor.gizmo.PropGizmo
import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.assets.AssetImport
import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.client.editor.assets.ContentBrowserPanel
import com.dimalab.storymodengine.client.editor.viewport.EditorCamera
import com.dimalab.storymodengine.client.editor.viewport.EditorViewport
import com.dimalab.storymodengine.client.editor.viewport.EditorWorldOps
import com.dimalab.storymodengine.client.editor.viewport.PropPlacement
import com.dimalab.storymodengine.client.editor.viewport.ViewportTool
import com.dimalab.storymodengine.client.editor.panels.ConsolePanel
import com.dimalab.storymodengine.client.editor.panels.PropertiesPanel
import com.dimalab.storymodengine.client.editor.history.AlignEdge
import com.dimalab.storymodengine.client.editor.history.EditorAlign
import com.dimalab.storymodengine.client.editor.history.EditorBookmarks
import com.dimalab.storymodengine.client.editor.history.EditorClipboard
import com.dimalab.storymodengine.client.editor.history.EditorHistory
import com.dimalab.storymodengine.client.editor.history.TransformPart
import com.dimalab.storymodengine.client.editor.prefab.Prefabs
import net.minecraft.core.Direction
import com.dimalab.storymodengine.client.ui.UiScreenRegistry
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.Screenshot
import org.lwjgl.glfw.GLFW

class EditorMenu(val title: String, val entries: List<EditorMenuEntry>)

sealed interface EditorMenuEntry {
    class Action(val id: String) : EditorMenuEntry
    class Soon(val title: String) : EditorMenuEntry
    class Submenu(val title: String, val entries: () -> List<EditorMenuEntry>) : EditorMenuEntry
    object Separator : EditorMenuEntry
}

private fun activeRecipe(): com.dimalab.storymodengine.client.editor.assetedit.docs.RecipeDocument? =
    com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeWorkspace.selectedDocument()
        ?: com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments.activeDocument()
            as? com.dimalab.storymodengine.client.editor.assetedit.docs.RecipeDocument

private fun activeCreativeTabs(): com.dimalab.storymodengine.client.editor.assetedit.docs.CreativeTabsDocument? =
    com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments.activeDocument()
        as? com.dimalab.storymodengine.client.editor.assetedit.docs.CreativeTabsDocument

private fun activeNpc(): com.dimalab.storymodengine.client.editor.assetedit.docs.NpcDocument? =
    com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments.activeDocument()
        as? com.dimalab.storymodengine.client.editor.assetedit.docs.NpcDocument

private fun activeVfx(): com.dimalab.storymodengine.client.editor.assetedit.docs.VfxDocument? =
    com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments.activeDocument()
        as? com.dimalab.storymodengine.client.editor.assetedit.docs.VfxDocument

private fun documentHistory(): com.dimalab.storymodengine.client.editor.assetedit.DocumentHistory? =
    com.dimalab.storymodengine.client.editor.cutscene.CutsceneEditing.focusedDocument()?.history ?: activeRecipe()?.history
        ?: activeCreativeTabs()?.history ?: activeNpc()?.history ?: activeVfx()?.history

private fun undoHere() {
    val cutscene = com.dimalab.storymodengine.client.editor.cutscene.CutsceneEditing.focusedDocument()
    if (cutscene != null && cutscene.history.canUndo) {
        com.dimalab.storymodengine.client.editor.cutscene.CutsceneEditing.undo()
        return
    }
    val creative = activeCreativeTabs()
    if (creative != null && creative.history.canUndo) {
        creative.undo()
        return
    }
    val npc = activeNpc()
    if (npc != null && npc.history.canUndo) {
        npc.undo()
        return
    }
    val vfx = activeVfx()
    if (vfx != null && vfx.history.canUndo) {
        vfx.undo()
        return
    }
    val document = activeRecipe()
    if (document != null && document.history.canUndo) document.undo() else EditorHistory.undo()
}

private fun redoHere() {
    val cutscene = com.dimalab.storymodengine.client.editor.cutscene.CutsceneEditing.focusedDocument()
    if (cutscene != null && cutscene.history.canRedo) {
        com.dimalab.storymodengine.client.editor.cutscene.CutsceneEditing.redo()
        return
    }
    val creative = activeCreativeTabs()
    if (creative != null && creative.history.canRedo) {
        creative.redo()
        return
    }
    val npc = activeNpc()
    if (npc != null && npc.history.canRedo) {
        npc.redo()
        return
    }
    val vfx = activeVfx()
    if (vfx != null && vfx.history.canRedo) {
        vfx.redo()
        return
    }
    val document = activeRecipe()
    if (document != null && document.history.canRedo) document.redo() else EditorHistory.redo()
}

object EditorBuiltins {

    private var registered = false

    val menus: List<EditorMenu> by lazy { buildMenus() }

    fun ensureRegistered() {
        if (registered) return
        registered = true
        com.dimalab.storymodengine.client.editor.settings.EditorSettings.ensureLoaded()
        registerPanels()
        registerActions()
    }

    private fun registerPanels() {
        com.dimalab.storymodengine.client.editor.props.SmeProperties.register(com.dimalab.storymodengine.client.editor.props.EntityProperties)
        EditorPanels.register(EditorPanel("objects", "Сцена", "outliner", DockSide.RIGHT) { com.dimalab.storymodengine.client.editor.panels.OutlinerPanel() })
        EditorPanels.register(EditorPanel("properties", "Детали", "properties", DockSide.RIGHT) { com.dimalab.storymodengine.client.editor.props.DetailsPanel() })
        EditorPanels.register(EditorPanel("history", "История", "undo", DockSide.RIGHT) { com.dimalab.storymodengine.client.editor.panels.HistoryPanel() })
        EditorPanels.register(EditorPanel("world", "Мир", "settings", DockSide.RIGHT) { com.dimalab.storymodengine.client.editor.world.WorldSettingsPanel() })
        EditorPanels.register(EditorPanel("content", "Контент", "content", DockSide.BOTTOM) { ContentBrowserPanel() })
        EditorPanels.register(EditorPanel("console", "Консоль", "console", DockSide.BOTTOM, badge = { EditorLogBuffer.unseenProblems }, autoOpen = false) { ConsolePanel() })
        EditorPanels.register(EditorPanel("sequencer", "Секвенсер", "sequencer", DockSide.BOTTOM, autoOpen = false) { com.dimalab.storymodengine.client.editor.cutscene.CutscenePanel() })
        EditorPanels.register(EditorPanel("diagnostics", "Диагностика", "bug", DockSide.BOTTOM, autoOpen = false) { com.dimalab.storymodengine.client.editor.panels.DiagnosticsPanel() })
    }

    private fun command(command: String) {
        Minecraft.getInstance().player?.connection?.sendCommand(command)
    }

    private fun registerActions() {
        val minecraft = Minecraft.getInstance()
        fun add(action: EditorAction) = EditorActions.register(action)

        registerSceneActions()

        add(EditorAction("file.reload", "Перезагрузить скрипты", "Файл", EditorShortcut(GLFW.GLFW_KEY_R, ctrl = true)) { command("reload") })
        add(EditorAction("file.screenshot", "Сделать скриншот (F2)", "Файл") {
            Screenshot.grab(minecraft.gameDirectory, minecraft.mainRenderTarget) { message ->
                minecraft.execute { minecraft.player?.displayClientMessage(message, false) }
            }
        })
        add(EditorAction("file.exit", "Выйти из редактора", "Файл", EditorShortcut(GLFW.GLFW_KEY_F7)) { EditorSession.closeEditor() })

        add(EditorAction("project.gameDir", "Открыть папку игры", "Проект") { Util.getPlatform().openFile(minecraft.gameDirectory) })
        add(EditorAction("project.resourcePacks", "Открыть папку resourcepacks", "Проект") { Util.getPlatform().openFile(minecraft.resourcePackDirectory.toFile()) })

        add(EditorAction("tools.gizmo", "Гизмо пропов вне редактора (K)", "Инструменты", checked = { PropGizmo.enabled }) { PropGizmo.toggle() })
        add(EditorAction("tools.uiDesigner", "UI Designer: HUD (F8)", "Инструменты") {
            EditorSession.closeEditor()
            com.dimalab.storymodengine.client.uidesigner.designer.UiDesigner.open(null, true)
        })
        add(EditorAction("tools.uiDesignerTitle", "UI Designer: главное меню", "Инструменты") {
            EditorSession.closeEditor()
            com.dimalab.storymodengine.client.uidesigner.designer.UiDesigner.open(net.minecraft.client.gui.screens.TitleScreen(), true)
        })
        add(EditorAction("tools.vfxDebug", "Отладка VFX (статистика и рамки)", "Инструменты", checked = { com.dimalab.storymodengine.client.vfx.debug.VfxDebug.enabled }) {
            com.dimalab.storymodengine.client.vfx.debug.VfxDebug.toggle()
        })
        add(EditorAction("tools.hitboxes", "Хитбоксы", "Инструменты", checked = { minecraft.entityRenderDispatcher.shouldRenderHitBoxes() }) {
            minecraft.entityRenderDispatcher.setRenderHitBoxes(!minecraft.entityRenderDispatcher.shouldRenderHitBoxes())
        })
        for (screen in UiScreenRegistry.all()) {
            add(EditorAction("tools.screen.${screen.id}", "Тестовый экран: ${screen.id}", "Инструменты") {
                EditorSession.closeEditor()
                command("sme ui open ${screen.id}")
            })
        }

        for (tool in ViewportTool.values()) {
            add(EditorAction("viewport.tool.${tool.name.lowercase()}", "Инструмент: ${tool.title} (${tool.keyLabel})", "Вьюпорт", checked = { EditorViewport.tool == tool }) {
                EditorViewport.selectTool(tool)
            })
        }
        add(EditorAction("viewport.snap", "Привязка к сетке", "Вьюпорт", checked = { EditorViewport.snapEnabled }) { EditorViewport.toggleSnap() })
        add(EditorAction("viewport.placeProp", "Разместить (Place Actors)…", "Вьюпорт", EditorShortcut(GLFW.GLFW_KEY_A, ctrl = true, shift = true), enabled = { EditorWorldOps.canEdit() }) {
            PropPlacement.cancel()
            com.dimalab.storymodengine.client.editor.viewport.PlaceActorsPopup.open = true
        })
        add(EditorAction("viewport.duplicate", "Дублировать выделенное", "Правка", EditorShortcut(GLFW.GLFW_KEY_D, ctrl = true), enabled = { EditorWorldOps.canEdit() && EditorSelection.entityId != null && EditorDocuments.active == null }) {
            EditorWorldOps.duplicate()
        })
        add(EditorAction("viewport.delete", "Удалить выделенное (Del)", "Правка", enabled = { EditorWorldOps.canEdit() && EditorSelection.entityId != null }) {
            EditorWorldOps.delete()
        })
        add(EditorAction("viewport.focus", "Фокус на выделенном (F)", "Вьюпорт", enabled = { EditorSelection.entityId != null }) {
            EditorWorldOps.selectedEntity()?.let { EditorCamera.focus(it) }
        })
        add(EditorAction("viewport.cameraReset", "Камера к игроку (Home)", "Вьюпорт", enabled = { EditorCamera.active }) { EditorCamera.resetToPlayer() })

        add(EditorAction("project.newVfx", "Новый VFX-эффект…", "Проект") { com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxCreation.open() })
        add(EditorAction("project.newRecipe", "Новый рецепт…", "Проект") { com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeCreation.open() })
        add(EditorAction("project.import", "Импортировать ассеты…", "Проект") { AssetImport.openPackFolder() })
        add(EditorAction("project.reindex", "Переиндексировать ассеты", "Проект") { AssetIndex.invalidate() })
        add(EditorAction("project.reloadFull", "Полная перезагрузка ресурсов", "Проект") { com.dimalab.storymodengine.client.runtime.SmeRuntimeClient.fullReload() })
        add(EditorAction("project.reloadData", "Перезагрузить данные сервера", "Проект") { com.dimalab.storymodengine.client.runtime.SmeRuntimeClient.dataReload() })

        add(EditorAction("world.settings", "Настройки мира", "Мир") { com.dimalab.storymodengine.client.editor.dock.EditorLayout.openPanel("world") })
        add(EditorAction("world.time.morning", "Время: утро", "Мир") { command("time set 0") })
        add(EditorAction("world.time.day", "Время: день", "Мир") { command("time set 6000") })
        add(EditorAction("world.time.night", "Время: ночь", "Мир") { command("time set 14000") })
        add(EditorAction("world.weather.clear", "Погода: ясно", "Мир") { command("weather clear") })
        add(EditorAction("world.weather.rain", "Погода: дождь", "Мир") { command("weather rain") })
        add(EditorAction("world.mode.creative", "Режим: творческий", "Мир") { command("gamemode creative") })
        add(EditorAction("world.mode.survival", "Режим: выживание", "Мир") { command("gamemode survival") })
        add(EditorAction("world.mode.spectator", "Режим: наблюдатель", "Мир") { command("gamemode spectator") })

        for (panel in EditorPanels.all()) {
            add(EditorAction("windows.panel.${panel.id}", "Панель: ${panel.title}", "Окна", checked = { EditorLayout.isPanelOpen(panel.id) }) {
                EditorLayout.togglePanel(panel.id)
            })
        }
        add(EditorAction("windows.palette", "Палитра команд", "Окна", EditorShortcut(GLFW.GLFW_KEY_P, ctrl = true)) {
            EditorSession.paletteOpen = !EditorSession.paletteOpen
        })
        add(EditorAction("windows.uiScaleUp", "Масштаб UI движка: крупнее", "Окна", EditorShortcut(GLFW.GLFW_KEY_EQUAL, ctrl = true)) { com.dimalab.storymodengine.client.ui.UiScale.increase() })
        add(EditorAction("windows.uiScaleDown", "Масштаб UI движка: мельче", "Окна", EditorShortcut(GLFW.GLFW_KEY_MINUS, ctrl = true)) { com.dimalab.storymodengine.client.ui.UiScale.decrease() })
        add(EditorAction("windows.uiScaleReset", "Масштаб UI движка: 100%", "Окна", EditorShortcut(GLFW.GLFW_KEY_0, ctrl = true)) { com.dimalab.storymodengine.client.ui.UiScale.reset() })
        add(EditorAction("windows.drawerConsole", "Ящик: Консоль", "Окна", EditorShortcut(GLFW.GLFW_KEY_SPACE, ctrl = true), checked = { com.dimalab.storymodengine.client.editor.assets.EditorDrawer.hosts("console") }) {
            com.dimalab.storymodengine.client.editor.assets.EditorDrawer.toggle("console")
        })
        add(EditorAction("windows.drawerContent", "Ящик: Контент", "Окна", checked = { com.dimalab.storymodengine.client.editor.assets.EditorDrawer.hosts("content") }) {
            com.dimalab.storymodengine.client.editor.assets.EditorDrawer.toggle("content")
        })
        add(EditorAction("project.settings", "Настройки движка…", "Проект", EditorShortcut(GLFW.GLFW_KEY_COMMA, ctrl = true)) {
            com.dimalab.storymodengine.client.editor.settings.EditorSettingsPage.toggle()
        })
        add(EditorAction("windows.resetLayout", "Сбросить раскладку", "Окна") { EditorLayout.reset() })
        add(EditorAction("windows.lockLayout", "Заблокировать раскладку", "Окна", checked = { EditorLayout.locked }) { EditorLayout.toggleLocked() })
        add(EditorAction("windows.maximize", "Развернуть группу", "Окна", EditorShortcut(GLFW.GLFW_KEY_SPACE, ctrl = true, shift = true)) {
            val group = EditorLayout.focused ?: EditorLayout.groupOf(DockTabs.VIEWPORT)
            if (group != null) EditorLayout.toggleMaximized(group)
        })
        add(EditorAction("windows.savePreset", "Мои раскладки…", "Окна") { EditorSession.dialog = EditorDialogKind.LAYOUTS })
        for (name in com.dimalab.storymodengine.client.editor.dock.DockPresets.builtin) {
            add(EditorAction("windows.preset.$name", "Раскладка: $name", "Окна") {
                com.dimalab.storymodengine.client.editor.dock.DockPresets.apply(name)
            })
        }
        add(EditorAction("windows.cascade", "Упорядочить окна", "Окна", enabled = { com.dimalab.storymodengine.client.editor.dock.EditorWindows.windows.isNotEmpty() }) {
            com.dimalab.storymodengine.client.editor.dock.EditorWindows.cascade()
        })
        add(EditorAction("windows.closeWindows", "Закрыть все окна", "Окна", enabled = { com.dimalab.storymodengine.client.editor.dock.EditorWindows.windows.isNotEmpty() }) {
            com.dimalab.storymodengine.client.editor.dock.EditorWindows.closeAll()
        })
        for (panel in EditorPanels.all()) {
            add(EditorAction("windows.float.${panel.id}", "В отдельном окне: ${panel.title}", "Окна", checked = { EditorLayout.isFloating(DockTabs.panel(panel.id)) }) {
                if (EditorLayout.isFloating(DockTabs.panel(panel.id))) EditorLayout.dockBack(DockTabs.panel(panel.id)) else EditorLayout.float(DockTabs.panel(panel.id))
            })
        }
        add(EditorAction("asset.window", "Открыть вкладку ассета в окне", "Ассеты", enabled = { EditorDocuments.active != null }) {
            EditorDocuments.active?.let { EditorDocuments.openInWindow(it) }
        })

        add(EditorAction("asset.save", "Сохранить ассет", "Ассеты", EditorShortcut(GLFW.GLFW_KEY_S, ctrl = true), enabled = { EditorDocuments.commandTarget()?.dirty == true }) {
            EditorDocuments.saveActive()
        })
        add(EditorAction("asset.close", "Закрыть вкладку", "Ассеты", EditorShortcut(GLFW.GLFW_KEY_W, ctrl = true), enabled = { EditorDocuments.commandTarget() != null }) {
            EditorDocuments.closeActive()
        })
        add(EditorAction("asset.next", "Следующая вкладка", "Ассеты", EditorShortcut(GLFW.GLFW_KEY_TAB, ctrl = true)) { EditorDocuments.cycle(false) })
        add(EditorAction("asset.previous", "Предыдущая вкладка", "Ассеты", EditorShortcut(GLFW.GLFW_KEY_TAB, ctrl = true, shift = true)) { EditorDocuments.cycle(true) })
        add(EditorAction("asset.level", "Вкладка «Уровень»", "Ассеты") { EditorDocuments.showLevel() })
        add(EditorAction("asset.closeAll", "Закрыть все вкладки ассетов", "Ассеты", enabled = { EditorDocuments.open.isNotEmpty() }) { EditorDocuments.closeAll() })

        add(EditorAction("help.about", "О StoryModEngine", "Справка") { EditorSession.dialog = EditorDialogKind.ABOUT })
        add(EditorAction("help.shortcuts", "Горячие клавиши", "Справка") { EditorSession.dialog = EditorDialogKind.SHORTCUTS })
    }


    private fun registerSceneActions() {
        fun add(action: EditorAction) = EditorActions.register(action)
        val level = { EditorDocuments.active == null }
        val hasSelection = { EditorSelection.count > 0 }
        val canEdit = { EditorWorldOps.canEdit() }

        add(EditorAction("edit.undo", "Отменить", "Правка", EditorShortcut(GLFW.GLFW_KEY_Z, ctrl = true), enabled = { documentHistory()?.canUndo ?: EditorHistory.canUndo }) { undoHere() })
        add(EditorAction("edit.redo", "Повторить", "Правка", EditorShortcut(GLFW.GLFW_KEY_Y, ctrl = true), enabled = { documentHistory()?.canRedo ?: EditorHistory.canRedo }) { redoHere() })
        add(EditorAction("edit.redoAlt", "Повторить (альтернатива)", "Правка", EditorShortcut(GLFW.GLFW_KEY_Z, ctrl = true, shift = true), enabled = { documentHistory()?.canRedo ?: EditorHistory.canRedo }) { redoHere() })
        add(EditorAction("edit.copy", "Копировать", "Правка", EditorShortcut(GLFW.GLFW_KEY_C, ctrl = true), enabled = { level() && hasSelection() && canEdit() }) { EditorClipboard.copy() })
        add(EditorAction("edit.cut", "Вырезать", "Правка", EditorShortcut(GLFW.GLFW_KEY_X, ctrl = true), enabled = { level() && hasSelection() && canEdit() }) { EditorClipboard.cut() })
        add(EditorAction("edit.paste", "Вставить под курсор", "Правка", EditorShortcut(GLFW.GLFW_KEY_V, ctrl = true), enabled = { level() && EditorClipboard.canPaste && canEdit() }) { EditorClipboard.paste() })
        add(EditorAction("edit.selectAll", "Выделить всё", "Правка", EditorShortcut(GLFW.GLFW_KEY_A, ctrl = true), enabled = level) {
            EditorSelection.set(EditorViewport.candidates().map { it.id }.toList())
        })
        add(EditorAction("edit.invert", "Инвертировать выделение", "Правка", EditorShortcut(GLFW.GLFW_KEY_I, ctrl = true), enabled = level) {
            EditorSelection.set(EditorViewport.candidates().map { it.id }.filter { !EditorSelection.isSelected(it) }.toList())
        })
        add(EditorAction("edit.deselect", "Снять выделение", "Правка", enabled = hasSelection) { EditorSelection.clear() })

        add(EditorAction("edit.copyTransform", "Копировать трансформацию", "Трансформация", EditorShortcut(GLFW.GLFW_KEY_C, ctrl = true, shift = true), enabled = { level() && hasSelection() }) {
            EditorClipboard.copyTransform()
        })
        add(EditorAction("edit.pasteTransform", "Вставить трансформацию целиком", "Трансформация", EditorShortcut(GLFW.GLFW_KEY_V, ctrl = true, shift = true), enabled = { level() && hasSelection() && EditorClipboard.transform != null }) {
            EditorClipboard.pasteTransform(TransformPart.ALL)
        })
        for (part in listOf(TransformPart.POSITION, TransformPart.ROTATION, TransformPart.SCALE)) {
            add(EditorAction("edit.paste.${part.name.lowercase()}", "Вставить ${part.title}", "Трансформация", enabled = { hasSelection() && EditorClipboard.transform != null }) {
                EditorClipboard.pasteTransform(part)
            })
        }
        add(EditorAction("edit.resetRotation", "Сбросить поворот", "Трансформация", enabled = hasSelection) { EditorClipboard.resetRotation() })
        add(EditorAction("edit.resetScale", "Сбросить масштаб", "Трансформация", enabled = hasSelection) { EditorClipboard.resetScale() })

        add(EditorAction("align.ground", "Опустить на землю (End)", "Выравнивание", enabled = hasSelection) { EditorAlign.dropToGround() })
        for (axis in listOf(Direction.Axis.X, Direction.Axis.Y, Direction.Axis.Z)) {
            for (edge in AlignEdge.values()) {
                add(EditorAction("align.${axis.name.lowercase()}.${edge.name.lowercase()}", "Выровнять ${axis.name} ${edge.title}", "Выравнивание", enabled = { EditorSelection.count >= 2 }) {
                    EditorAlign.align(axis, edge)
                })
            }
        }
        for (axis in listOf(Direction.Axis.X, Direction.Axis.Z)) {
            add(EditorAction("align.distribute.${axis.name.lowercase()}", "Распределить по ${axis.name}", "Выравнивание", enabled = { EditorSelection.count >= 3 }) {
                EditorAlign.distribute(axis)
            })
        }

        add(EditorAction("view.hide", "Скрыть выделенное (H)", "Вид", enabled = hasSelection) { EditorViewport.hideSelection() })
        add(EditorAction("view.showAll", "Показать всё (Alt+H)", "Вид") { EditorSceneState.showAll() })
        add(EditorAction("view.isolate", "Изолировать выделенное (Shift+H)", "Вид", checked = { EditorViewport.isolating() }) { EditorViewport.isolateSelection() })
        add(EditorAction("view.gameView", "Игровой вид без помощников (G)", "Вид", checked = { EditorViewport.gameView }) { EditorViewport.toggleGameView() })
        add(EditorAction("view.cameraPreview", "Предпросмотр камеры (картинка в картинке)", "Вид", checked = { com.dimalab.storymodengine.client.editor.viewport.CameraPreview.enabled }) {
            com.dimalab.storymodengine.client.editor.viewport.CameraPreview.toggle()
        })
        add(EditorAction("view.localSpace", "Локальные оси гизмо (T)", "Вид", checked = { EditorViewport.localSpace }) { EditorViewport.toggleSpace() })
        add(EditorAction(
            "view.density",
            "Плотный интерфейс",
            "Вид",
            checked = { EditorSession.density == com.dimalab.storymodengine.client.ui.UiDensity.COMPACT },
        ) { EditorSession.toggleDensity() })
        add(EditorAction("view.pivotCenter", "Центр вращения — центр выделения", "Вид", checked = { EditorViewport.pivotCenter }) {
            EditorViewport.pivotCenter = !EditorViewport.pivotCenter
        })
        add(EditorAction("view.surfaceSnap", "Прилипание к поверхности", "Вид", checked = { EditorViewport.surfaceSnap }) {
            EditorViewport.surfaceSnap = !EditorViewport.surfaceSnap
        })
        for (slot in 1..9) {
            add(EditorAction("camera.save.$slot", "Сохранить закладку камеры $slot", "Камера", EditorShortcut(GLFW.GLFW_KEY_0 + slot, ctrl = true)) { EditorBookmarks.save(slot) })
            add(EditorAction("camera.go.$slot", "Перейти к закладке $slot ($slot)", "Камера", enabled = { EditorBookmarks.has(slot) }) { EditorBookmarks.go(slot) })
        }

        add(EditorAction("prefab.save", "Сохранить выделенное как префаб…", "Префабы", enabled = { hasSelection() && canEdit() }) {
            Prefabs.saveDialogOpen = true
        })
    }

    private fun buildMenus(): List<EditorMenu> = listOf(
        EditorMenu("Файл", listOf(
            EditorMenuEntry.Action("asset.save"),
            EditorMenuEntry.Action("asset.close"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Action("file.reload"),
            EditorMenuEntry.Action("file.screenshot"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Action("file.exit"),
        )),
        EditorMenu("Правка", listOf(
            EditorMenuEntry.Action("edit.undo"),
            EditorMenuEntry.Action("edit.redo"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Action("edit.copy"),
            EditorMenuEntry.Action("edit.cut"),
            EditorMenuEntry.Action("edit.paste"),
            EditorMenuEntry.Action("viewport.duplicate"),
            EditorMenuEntry.Action("viewport.delete"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Action("edit.selectAll"),
            EditorMenuEntry.Action("edit.invert"),
            EditorMenuEntry.Action("edit.deselect"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Submenu("Трансформация") {
                listOf("edit.copyTransform", "edit.pasteTransform", "edit.paste.position", "edit.paste.rotation", "edit.paste.scale", "edit.resetRotation", "edit.resetScale")
                    .map { EditorMenuEntry.Action(it) }
            },
            EditorMenuEntry.Submenu("Выравнивание") {
                listOf(EditorMenuEntry.Action("align.ground"), EditorMenuEntry.Separator) +
                    listOf("x", "y", "z").flatMap { axis -> listOf("min", "center", "max").map { EditorMenuEntry.Action("align.$axis.$it") } } +
                    listOf(EditorMenuEntry.Separator, EditorMenuEntry.Action("align.distribute.x"), EditorMenuEntry.Action("align.distribute.z"))
            },
            EditorMenuEntry.Separator,
            EditorMenuEntry.Action("prefab.save"),
        )),
        EditorMenu("Вид", listOf(
            EditorMenuEntry.Action("view.hide"),
            EditorMenuEntry.Action("view.showAll"),
            EditorMenuEntry.Action("view.isolate"),
            EditorMenuEntry.Action("view.gameView"),
            EditorMenuEntry.Action("view.cameraPreview"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Action("view.density"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Action("view.localSpace"),
            EditorMenuEntry.Action("view.pivotCenter"),
            EditorMenuEntry.Action("view.surfaceSnap"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Submenu("Закладки камеры: перейти") { (1..9).map { EditorMenuEntry.Action("camera.go.$it") } },
            EditorMenuEntry.Submenu("Закладки камеры: сохранить") { (1..9).map { EditorMenuEntry.Action("camera.save.$it") } },
        )),
        EditorMenu("Проект", listOf(
            EditorMenuEntry.Action("project.gameDir"),
            EditorMenuEntry.Action("project.resourcePacks"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Action("project.settings"),
            EditorMenuEntry.Action("project.newVfx"),
            EditorMenuEntry.Action("project.import"),
            EditorMenuEntry.Action("project.reindex"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Soon("Новый проект…"),
        )),
        EditorMenu("Инструменты", listOf(
            EditorMenuEntry.Submenu("Инструмент вьюпорта") { ViewportTool.values().map { EditorMenuEntry.Action("viewport.tool.${it.name.lowercase()}") } },
            EditorMenuEntry.Action("viewport.snap"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Action("viewport.placeProp"),
            EditorMenuEntry.Action("viewport.duplicate"),
            EditorMenuEntry.Action("viewport.delete"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Action("viewport.focus"),
            EditorMenuEntry.Action("viewport.cameraReset"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Action("tools.uiDesigner"),
            EditorMenuEntry.Action("tools.uiDesignerTitle"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Action("tools.gizmo"),
            EditorMenuEntry.Action("tools.vfxDebug"),
            EditorMenuEntry.Action("tools.hitboxes"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Submenu("Тестовые экраны") {
                EditorActions.all().filter { it.id.startsWith("tools.screen.") }.map { EditorMenuEntry.Action(it.id) }
            },
        )),
        EditorMenu("Мир", listOf(
            EditorMenuEntry.Action("world.settings"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Submenu("Время") { listOf("morning", "day", "night").map { EditorMenuEntry.Action("world.time.$it") } },
            EditorMenuEntry.Submenu("Погода") { listOf("clear", "rain").map { EditorMenuEntry.Action("world.weather.$it") } },
            EditorMenuEntry.Submenu("Режим игры") { listOf("creative", "survival", "spectator").map { EditorMenuEntry.Action("world.mode.$it") } },
        )),
        EditorMenu("Сборка", listOf(
            EditorMenuEntry.Soon("Собрать мод"),
            EditorMenuEntry.Soon("Запустить"),
        )),
        EditorMenu("Окна", listOf(
            EditorMenuEntry.Submenu("Панели") { EditorPanels.all().map { EditorMenuEntry.Action("windows.panel.${it.id}") } },
            EditorMenuEntry.Submenu("Открепить в окно") { EditorPanels.all().map { EditorMenuEntry.Action("windows.float.${it.id}") } },
            EditorMenuEntry.Action("windows.drawerConsole"),
            EditorMenuEntry.Action("windows.drawerContent"),
            EditorMenuEntry.Action("windows.cascade"),
            EditorMenuEntry.Action("windows.closeWindows"),
            EditorMenuEntry.Action("windows.palette"),
            EditorMenuEntry.Submenu("Масштаб UI") { listOf("Up", "Down", "Reset").map { EditorMenuEntry.Action("windows.uiScale$it") } },
            EditorMenuEntry.Separator,
            EditorMenuEntry.Action("asset.level"),
            EditorMenuEntry.Action("asset.next"),
            EditorMenuEntry.Action("asset.previous"),
            EditorMenuEntry.Action("asset.window"),
            EditorMenuEntry.Action("asset.closeAll"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Submenu("Раскладки") {
                com.dimalab.storymodengine.client.editor.dock.DockPresets.builtin.map { EditorMenuEntry.Action("windows.preset.$it") }
            },
            EditorMenuEntry.Action("windows.savePreset"),
            EditorMenuEntry.Action("windows.lockLayout"),
            EditorMenuEntry.Action("windows.maximize"),
            EditorMenuEntry.Action("windows.resetLayout"),
        )),
        EditorMenu("Справка", listOf(
            EditorMenuEntry.Action("help.about"),
            EditorMenuEntry.Action("help.shortcuts"),
        )),
    )
}

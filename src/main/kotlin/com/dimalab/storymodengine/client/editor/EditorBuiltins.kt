package com.dimalab.storymodengine.client.editor

import com.dimalab.storymodengine.client.editor.dock.DockSide
import com.dimalab.storymodengine.client.editor.dock.EditorLayout
import com.dimalab.storymodengine.client.editor.dock.EditorPanel
import com.dimalab.storymodengine.client.editor.dock.EditorPanels
import com.dimalab.storymodengine.client.editor.gizmo.PropGizmo
import com.dimalab.storymodengine.client.editor.assets.AssetImport
import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.client.editor.assets.ContentBrowserPanel
import com.dimalab.storymodengine.client.editor.viewport.EditorCamera
import com.dimalab.storymodengine.client.editor.viewport.EditorViewport
import com.dimalab.storymodengine.client.editor.viewport.EditorWorldOps
import com.dimalab.storymodengine.client.editor.viewport.PropPlacement
import com.dimalab.storymodengine.client.editor.viewport.ViewportTool
import com.dimalab.storymodengine.client.editor.panels.ConsolePanel
import com.dimalab.storymodengine.client.editor.panels.ObjectsPanel
import com.dimalab.storymodengine.client.editor.panels.PropertiesPanel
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

object EditorBuiltins {

    private var registered = false

    val menus: List<EditorMenu> by lazy { buildMenus() }

    fun ensureRegistered() {
        if (registered) return
        registered = true
        registerPanels()
        registerActions()
    }

    private fun registerPanels() {
        EditorPanels.register(EditorPanel("objects", "Объекты", "objects", DockSide.LEFT) { ObjectsPanel() })
        EditorPanels.register(EditorPanel("properties", "Свойства", "properties", DockSide.RIGHT) { PropertiesPanel() })
        EditorPanels.register(EditorPanel("content", "Контент", "content", DockSide.BOTTOM) { ContentBrowserPanel() })
        EditorPanels.register(EditorPanel("console", "Консоль", "console", DockSide.BOTTOM, badge = { EditorLogBuffer.unseenProblems }) { ConsolePanel() })
    }

    private fun command(command: String) {
        Minecraft.getInstance().player?.connection?.sendCommand(command)
    }

    private fun registerActions() {
        val minecraft = Minecraft.getInstance()
        fun add(action: EditorAction) = EditorActions.register(action)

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
        add(EditorAction("viewport.placeProp", "Разместить проп…", "Вьюпорт", EditorShortcut(GLFW.GLFW_KEY_A, ctrl = true, shift = true), enabled = { EditorWorldOps.canEdit() }) {
            PropPlacement.cancel()
            EditorViewport.pickerOpen = true
        })
        add(EditorAction("viewport.duplicate", "Дублировать выделенное", "Вьюпорт", EditorShortcut(GLFW.GLFW_KEY_D, ctrl = true), enabled = { EditorWorldOps.canEdit() && EditorSelection.entityId != null }) {
            EditorWorldOps.duplicate()
        })
        add(EditorAction("viewport.delete", "Удалить выделенное (Del)", "Вьюпорт", enabled = { EditorWorldOps.canEdit() && EditorSelection.entityId != null }) {
            EditorWorldOps.delete()
        })
        add(EditorAction("viewport.focus", "Фокус на выделенном (F)", "Вьюпорт", enabled = { EditorSelection.entityId != null }) {
            EditorWorldOps.selectedEntity()?.let { EditorCamera.focus(it) }
        })
        add(EditorAction("viewport.cameraReset", "Камера к игроку (Home)", "Вьюпорт", enabled = { EditorCamera.active }) { EditorCamera.resetToPlayer() })

        add(EditorAction("project.import", "Импортировать ассеты…", "Проект") { AssetImport.openPackFolder() })
        add(EditorAction("project.reindex", "Переиндексировать ассеты", "Проект") { AssetIndex.invalidate() })

        add(EditorAction("world.time.morning", "Время: утро", "Мир") { command("time set 0") })
        add(EditorAction("world.time.day", "Время: день", "Мир") { command("time set 6000") })
        add(EditorAction("world.time.night", "Время: ночь", "Мир") { command("time set 14000") })
        add(EditorAction("world.weather.clear", "Погода: ясно", "Мир") { command("weather clear") })
        add(EditorAction("world.weather.rain", "Погода: дождь", "Мир") { command("weather rain") })
        add(EditorAction("world.mode.creative", "Режим: творческий", "Мир") { command("gamemode creative") })
        add(EditorAction("world.mode.survival", "Режим: выживание", "Мир") { command("gamemode survival") })
        add(EditorAction("world.mode.spectator", "Режим: наблюдатель", "Мир") { command("gamemode spectator") })

        for (panel in EditorPanels.all()) {
            add(EditorAction("windows.panel.${panel.id}", "Панель: ${panel.title}", "Окна", checked = { EditorLayout.isOpen(panel.id) }) {
                EditorLayout.toggle(panel.id)
            })
        }
        add(EditorAction("windows.palette", "Палитра команд", "Окна", EditorShortcut(GLFW.GLFW_KEY_P, ctrl = true)) {
            EditorSession.paletteOpen = !EditorSession.paletteOpen
        })
        add(EditorAction("windows.resetLayout", "Сбросить раскладку", "Окна") { EditorLayout.reset() })

        add(EditorAction("help.about", "О StoryModEngine", "Справка") { EditorSession.dialog = EditorDialogKind.ABOUT })
        add(EditorAction("help.shortcuts", "Горячие клавиши", "Справка") { EditorSession.dialog = EditorDialogKind.SHORTCUTS })
    }

    private fun buildMenus(): List<EditorMenu> = listOf(
        EditorMenu("Файл", listOf(
            EditorMenuEntry.Action("file.reload"),
            EditorMenuEntry.Action("file.screenshot"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Action("file.exit"),
        )),
        EditorMenu("Правка", listOf(
            EditorMenuEntry.Soon("Отменить"),
            EditorMenuEntry.Soon("Повторить"),
        )),
        EditorMenu("Проект", listOf(
            EditorMenuEntry.Action("project.gameDir"),
            EditorMenuEntry.Action("project.resourcePacks"),
            EditorMenuEntry.Separator,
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
            EditorMenuEntry.Action("tools.gizmo"),
            EditorMenuEntry.Action("tools.hitboxes"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Submenu("Тестовые экраны") {
                EditorActions.all().filter { it.id.startsWith("tools.screen.") }.map { EditorMenuEntry.Action(it.id) }
            },
        )),
        EditorMenu("Мир", listOf(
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
            EditorMenuEntry.Action("windows.palette"),
            EditorMenuEntry.Separator,
            EditorMenuEntry.Action("windows.resetLayout"),
        )),
        EditorMenu("Справка", listOf(
            EditorMenuEntry.Action("help.about"),
            EditorMenuEntry.Action("help.shortcuts"),
        )),
    )
}

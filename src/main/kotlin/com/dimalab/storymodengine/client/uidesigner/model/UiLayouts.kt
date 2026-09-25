package com.dimalab.storymodengine.client.uidesigner.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.screens.ConnectScreen
import net.minecraft.client.gui.screens.LanguageSelectScreen
import net.minecraft.client.gui.screens.OptionsScreen
import net.minecraft.client.gui.screens.PauseScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.gui.screens.VideoSettingsScreen
import net.minecraft.client.gui.screens.controls.ControlsScreen
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen
import net.minecraft.client.gui.screens.packs.PackSelectionScreen
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen
import net.minecraft.network.chat.contents.LiteralContents
import net.minecraft.network.chat.contents.TranslatableContents
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager
import java.util.IdentityHashMap

object ScreenIds {

    const val HUD = "minecraft:hud"

    private val known: List<Pair<Class<out Screen>, Pair<String, String>>> = listOf(
        TitleScreen::class.java to ("minecraft:title" to "Главное меню"),
        PauseScreen::class.java to ("minecraft:pause" to "Меню паузы"),
        OptionsScreen::class.java to ("minecraft:options" to "Настройки"),
        VideoSettingsScreen::class.java to ("minecraft:video_settings" to "Настройки графики"),
        ControlsScreen::class.java to ("minecraft:controls" to "Управление"),
        LanguageSelectScreen::class.java to ("minecraft:language" to "Язык"),
        PackSelectionScreen::class.java to ("minecraft:resource_packs" to "Пакеты ресурсов"),
        SelectWorldScreen::class.java to ("minecraft:select_world" to "Одиночная игра"),
        CreateWorldScreen::class.java to ("minecraft:create_world" to "Создание мира"),
        JoinMultiplayerScreen::class.java to ("minecraft:multiplayer" to "Сетевая игра"),
        ConnectScreen::class.java to ("minecraft:connect" to "Подключение"),
    )

    fun idOf(screen: Screen): String {
        for ((type, info) in known) {
            if (type == screen.javaClass) return info.first
        }
        return "class:" + screen.javaClass.name
    }

    fun titleOf(id: String): String {
        if (id == HUD) return "HUD"
        known.firstOrNull { it.second.first == id }?.let { return it.second.second }
        return id.removePrefix("class:").substringAfterLast('.')
    }

    fun fileName(id: String): String = id.replace(':', '_').replace('.', '_').replace('/', '_').lowercase()
}

object WidgetKeys {

    fun labelKey(widget: AbstractWidget): String {
        val contents = widget.message.contents
        return when (contents) {
            is TranslatableContents -> contents.key
            is LiteralContents -> contents.text()
            else -> widget.message.string
        }
    }

    fun keys(widgets: List<AbstractWidget>): Map<AbstractWidget, String> {
        val counts = HashMap<String, Int>()
        val result = IdentityHashMap<AbstractWidget, String>()
        for (widget in widgets) {
            val base = widget.javaClass.simpleName.ifEmpty { "Widget" } + ":" + labelKey(widget)
            val index = counts.getOrDefault(base, 0)
            counts[base] = index + 1
            result[widget] = "$base#$index"
        }
        return result
    }
}

object UiLayouts {

    private val gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()

    private val loaded = HashMap<String, UiLayout>()
    private val local = HashMap<String, UiLayout>()

    var revision by mutableStateOf(0)
        private set

    fun layout(id: String): UiLayout? = local[id] ?: loaded[id]

    fun hudLayout(): UiLayout? = layout(ScreenIds.HUD)

    fun editable(id: String): UiLayout = copy(layout(id) ?: UiLayout().also { it.target = id })

    fun putLocal(layout: UiLayout) {
        layout.normalize()
        local[layout.target] = layout
        revision++
    }

    fun discardLocal(id: String) {
        local.remove(id)
        revision++
    }

    fun save(layout: UiLayout) {
        layout.normalize()
        local[layout.target] = layout
        val id = ResourceLocation("storymodengine", "sme_layouts/${ScreenIds.fileName(layout.target)}.json")
        ProjectPack.writeJson(id, gson.toJsonTree(layout).asJsonObject)
        ProjectPack.ensureEnabled()
        loaded[layout.target] = copy(layout)
        revision++
        EngineLog.channel("UiDesigner").success("Макет «{}» сохранён в «{}»", ScreenIds.titleOf(layout.target), ProjectPack.NAME)
    }

    fun copy(layout: UiLayout): UiLayout = gson.fromJson(gson.toJson(layout), UiLayout::class.java).also { it.normalize() }

    fun toJson(layout: UiLayout): String = gson.toJson(layout)

    fun fromJson(text: String): UiLayout = gson.fromJson(text, UiLayout::class.java).also { it.normalize() }

    @JvmStatic
    fun reload(manager: ResourceManager) {
        loaded.clear()
        try {
            val files = manager.listResourceStacks("sme_layouts") { it.path.endsWith(".json") }
            for ((location, stack) in files) {
                val resource = stack.lastOrNull() ?: continue
                try {
                    val json = resource.open().use { gson.fromJson(it.reader(Charsets.UTF_8), JsonObject::class.java) }
                    val layout = gson.fromJson(json, UiLayout::class.java)
                    layout.normalize()
                    if (layout.target.isEmpty()) continue
                    loaded[layout.target] = layout
                } catch (e: Exception) {
                    EngineLog.channel("UiDesigner").warn("Не удалось прочитать макет {}: {}", location, e.toString())
                }
            }
        } catch (e: Exception) {
            EngineLog.channel("UiDesigner").warn("Не удалось перечитать макеты: {}", e.toString())
        }
        local.clear()
        revision++
    }
}

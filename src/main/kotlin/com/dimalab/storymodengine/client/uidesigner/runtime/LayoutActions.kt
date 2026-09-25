package com.dimalab.storymodengine.client.uidesigner.runtime

import com.dimalab.storymodengine.client.ui.UiScreenRegistry
import com.dimalab.storymodengine.client.ui.screen.SmeUiScreen
import com.dimalab.storymodengine.client.uidesigner.model.ActionType
import com.dimalab.storymodengine.client.uidesigner.model.LayoutElement
import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.LanguageSelectScreen
import net.minecraft.client.gui.screens.OptionsScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen
import net.minecraft.nbt.CompoundTag
import net.minecraftforge.client.gui.ModListScreen

object LayoutActions {

    val screens: List<Pair<String, String>> = listOf(
        "title" to "Главное меню",
        "select_world" to "Одиночная игра",
        "multiplayer" to "Сетевая игра",
        "options" to "Настройки",
        "language" to "Язык",
        "resource_packs" to "Пакеты ресурсов",
        "mods" to "Список модов",
    )

    fun open(target: String, parent: Screen?) {
        val minecraft = Minecraft.getInstance()
        val screen: Screen? = when (target) {
            "title" -> TitleScreen()
            "select_world" -> SelectWorldScreen(parent)
            "multiplayer" -> JoinMultiplayerScreen(parent ?: TitleScreen())
            "options" -> OptionsScreen(parent, minecraft.options)
            "language" -> LanguageSelectScreen(parent, minecraft.options, minecraft.languageManager)
            "resource_packs" -> {
                minecraft.setScreen(net.minecraft.client.gui.screens.packs.PackSelectionScreen(
                    minecraft.resourcePackRepository,
                    { repository ->
                        minecraft.options.updateResourcePacks(repository)
                        minecraft.setScreen(parent)
                    },
                    minecraft.resourcePackDirectory,
                    net.minecraft.network.chat.Component.translatable("resourcePack.title"),
                ))
                return
            }
            "mods" -> ModListScreen(parent)
            else -> null
        }
        if (screen == null) {
            EngineLog.channel("UiDesigner").warn("Неизвестный экран «{}»", target)
            return
        }
        minecraft.setScreen(screen)
    }

    fun run(element: LayoutElement, current: Screen?) {
        val minecraft = Minecraft.getInstance()
        when (element.action) {
            ActionType.NONE -> Unit
            ActionType.OPEN_SCREEN -> open(element.actionTarget, current)
            ActionType.OPEN_SME_SCREEN -> {
                val definition = UiScreenRegistry.get(element.actionTarget)
                if (definition == null) {
                    EngineLog.channel("UiDesigner").warn("Экран SME «{}» не зарегистрирован", element.actionTarget)
                } else {
                    minecraft.setScreen(SmeUiScreen(-1, definition, CompoundTag()))
                }
            }
            ActionType.CLOSE -> current?.onClose()
            ActionType.QUIT -> if (minecraft.level == null) minecraft.stop() else current?.onClose()
        }
    }
}

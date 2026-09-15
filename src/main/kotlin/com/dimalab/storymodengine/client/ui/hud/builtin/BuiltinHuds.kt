package com.dimalab.storymodengine.client.ui.hud.builtin

import com.dimalab.storymodengine.client.ui.hud.UiHudDefinition

/** The engine's own HUD overlays, shown once when the HUD first draws and kept mounted; each draws nothing while idle. */
internal object BuiltinHuds {
    val all: List<UiHudDefinition> = listOf(
        QuestTrackerHudDefinition,
        SubtitleHudDefinition,
        DialogueHudDefinition,
        QuestToastHudDefinition,
        CinematicTopHudDefinition,
    )
}

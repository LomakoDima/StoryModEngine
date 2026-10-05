package com.dimalab.storymodengine.client.ui.hud.builtin

import com.dimalab.storymodengine.client.ui.hud.UiHudDefinition

internal object BuiltinHuds {
    val all: List<UiHudDefinition> = listOf(
        QuestTrackerHudDefinition,
        CutsceneVideoHudDefinition,
        SubtitleHudDefinition,
        DialogueHudDefinition,
        QuestToastHudDefinition,
        CinematicTopHudDefinition,
        com.dimalab.storymodengine.client.replay.ReplayHudDefinition,
        com.dimalab.storymodengine.client.ui.time.TimerHudDefinition,
    )
}

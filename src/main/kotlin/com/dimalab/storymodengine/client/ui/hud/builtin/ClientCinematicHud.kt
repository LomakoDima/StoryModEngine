package com.dimalab.storymodengine.client.ui.hud.builtin

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.common.cinematic.state.FadeState
import com.dimalab.storymodengine.common.cinematic.state.Subtitle
import com.dimalab.storymodengine.common.cinematic.state.TitleCardState

/**
 * What the cinematic HUD shows, as Compose state — the current title card, fade and subtitle, set each tick by
 * `ClientTitleCardPlayer` and `ClientCutscenePlayer` and drawn by [CinematicHud]. Plain data in, nothing decided here.
 */
object ClientCinematicHud {

    var titleCard: TitleCardState? by mutableStateOf(null)
        private set
    var fade: FadeState? by mutableStateOf(null)
        private set
    var subtitle: Subtitle? by mutableStateOf(null)
        private set
    var subtitleOpacity: Float by mutableStateOf(0f)
        private set

    @JvmStatic
    fun showTitleCard(state: TitleCardState) {
        titleCard = state
    }

    @JvmStatic
    fun clearTitleCard() {
        titleCard = null
    }

    @JvmStatic
    fun showFade(state: FadeState) {
        fade = state
    }

    @JvmStatic
    fun clearFade() {
        fade = null
    }

    @JvmStatic
    fun showSubtitle(line: Subtitle, opacity: Float) {
        subtitle = line
        subtitleOpacity = opacity
    }

    @JvmStatic
    fun clearSubtitle() {
        subtitle = null
    }

    @JvmStatic
    fun clearAll() {
        titleCard = null
        fade = null
        subtitle = null
    }
}

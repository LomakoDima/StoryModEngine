package com.dimalab.storymodengine.client.ui.hud

import androidx.compose.runtime.Composable
import com.dimalab.storymodengine.client.ui.UiScope
import java.util.concurrent.ConcurrentHashMap

/** Where a HUD overlay draws, relative to vanilla's HUD and to screens. */
enum class UiHudLayer {
    /** Under every vanilla HUD element. */
    BELOW_HUD,

    /** Over the hotbar, health and the rest of vanilla's HUD, under chat and the player list. */
    HUD,

    /** Over all of vanilla's HUD, chat included. */
    ABOVE_HUD,

    /** Over everything, open screens included, and still drawn when F1 hides the HUD — for fades and title cards. */
    TOP,
}

/**
 * What one `@UiHud`-annotated function returns: a HUD overlay's id, its [layer] and its [order] within that layer (lower
 * draws first), and its content. The content composes under the same [UiScope]/`LocalUiData` a screen gets, and stays
 * mounted from `show` until `hide` — opening or closing screens does not touch it.
 */
data class UiHudDefinition(
    val id: String,
    val layer: UiHudLayer = UiHudLayer.HUD,
    val order: Int = 0,
    val content: @Composable UiScope.() -> Unit,
)

/** `hudId -> UiHudDefinition`, filled once at client startup by `UiScreenDiscovery`. */
object UiHudRegistry {

    private val huds = ConcurrentHashMap<String, UiHudDefinition>()

    @JvmStatic
    fun register(definition: UiHudDefinition) {
        huds[definition.id] = definition
    }

    @JvmStatic
    fun get(id: String): UiHudDefinition? = huds[id]
}

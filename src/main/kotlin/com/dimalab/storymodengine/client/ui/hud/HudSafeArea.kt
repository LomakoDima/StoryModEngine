package com.dimalab.storymodengine.client.ui.hud

import androidx.compose.runtime.Composable
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiContent
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.translate

/**
 * The part of the screen HUD content can use without covering vanilla's own HUD, in GUI units: [bottom] clears the
 * hotbar and the health, food and armour rows as they currently stand; [top] and [side] are plain margins.
 */
data class HudSafeArea(
    val screenWidth: Float,
    val screenHeight: Float,
    val top: Float,
    val bottom: Float,
    val side: Float,
)

/** The current safe area; reading it recomposes when it changes (a new health row, a resized window). */
@Composable
fun hudSafeArea(): HudSafeArea = UiHudHost.safeAreaState.value

/** A screen position for HUD content — a corner, the middle of an edge, or the centre. */
enum class HudAlignment(internal val horizontal: UiAlign, internal val vertical: UiAlign) {
    TOP_LEFT(UiAlign.START, UiAlign.START),
    TOP_CENTER(UiAlign.CENTER, UiAlign.START),
    TOP_RIGHT(UiAlign.END, UiAlign.START),
    CENTER_LEFT(UiAlign.START, UiAlign.CENTER),
    CENTER(UiAlign.CENTER, UiAlign.CENTER),
    CENTER_RIGHT(UiAlign.END, UiAlign.CENTER),
    BOTTOM_LEFT(UiAlign.START, UiAlign.END),
    BOTTOM_CENTER(UiAlign.CENTER, UiAlign.END),
    BOTTOM_RIGHT(UiAlign.END, UiAlign.END),
}

/**
 * Places [content] at [alignment] inside the [HudSafeArea], [margin] further in and shifted by [offsetX]/[offsetY].
 * Content in the middle row starts just under the crosshair instead of on it, so centred HUD never covers where the
 * player aims.
 */
@Composable
fun HudAnchor(
    alignment: HudAlignment,
    margin: Float = 6f,
    offsetX: Float = 0f,
    offsetY: Float = 0f,
    content: UiContent,
) {
    val safe = hudSafeArea()
    val middleRow = alignment.vertical == UiAlign.CENTER
    val top = if (middleRow) safe.screenHeight / 2f + CROSSHAIR_CLEARANCE else safe.top + margin
    Box(
        modifier = Modifier
            .size(UiLength.Percent(100f), UiLength.Percent(100f))
            .padding(safe.side + margin, top, safe.side + margin, safe.bottom + margin),
    ) {
        Box(
            modifier = Modifier
                .align(alignment.horizontal, if (middleRow) UiAlign.START else alignment.vertical)
                .translate(offsetX, offsetY),
            content = content,
        )
    }
}

/** Half the crosshair plus a little air. */
private const val CROSSHAIR_CLEARANCE = 12f

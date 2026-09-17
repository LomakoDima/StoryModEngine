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

data class HudSafeArea(
    val screenWidth: Float,
    val screenHeight: Float,
    val top: Float,
    val bottom: Float,
    val side: Float,
)

@Composable
fun hudSafeArea(): HudSafeArea = UiHudHost.safeAreaState.value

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

private const val CROSSHAIR_CLEARANCE = 12f

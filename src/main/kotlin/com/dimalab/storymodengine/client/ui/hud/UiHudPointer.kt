package com.dimalab.storymodengine.client.ui.hud

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

/**
 * Asks for the pointer while [active]: the cursor is freed and the mouse, the arrow keys, Enter and the hotbar digits
 * go to this overlay (see [UiHudHost]). Released when [active] turns false or the composable leaves. The overlay that
 * asked last holds it. Does nothing outside a HUD overlay.
 */
@Composable
fun HudPointerCapture(active: Boolean) {
    val surface = LocalHudSurface.current ?: return
    DisposableEffect(surface, active) {
        if (active) {
            UiHudHost.requestPointer(surface)
        }
        onDispose {
            UiHudHost.releasePointer(surface)
        }
    }
}

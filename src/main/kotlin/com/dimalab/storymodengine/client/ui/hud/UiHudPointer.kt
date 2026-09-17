package com.dimalab.storymodengine.client.ui.hud

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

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

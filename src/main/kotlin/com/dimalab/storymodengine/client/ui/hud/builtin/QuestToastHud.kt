package com.dimalab.storymodengine.client.ui.hud.builtin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.ui.AnimatedVisibility
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.elevation
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.RichText
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.hud.HudAlignment
import com.dimalab.storymodengine.client.ui.hud.HudAnchor
import com.dimalab.storymodengine.client.ui.hud.UiHudDefinition
import com.dimalab.storymodengine.client.ui.hud.UiHudLayer
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.withAlpha
import kotlinx.coroutines.isActive

object ClientQuestToasts {

    class Toast(val id: Long, val message: String)

    internal val toasts = mutableStateListOf<Toast>()
    private var nextId = 0L

    @JvmStatic
    fun push(message: String) {
        toasts.add(Toast(nextId++, message))
        while (toasts.size > MAX_TOASTS) {
            toasts.removeAt(0)
        }
    }

    @JvmStatic
    fun clear() {
        toasts.clear()
    }

    private const val MAX_TOASTS = 3
}

internal val QuestToastHudDefinition = UiHudDefinition("storymodengine:quest_toasts", UiHudLayer.ABOVE_HUD) { QuestToastHud() }

@Composable
private fun QuestToastHud() {
    if (ClientQuestToasts.toasts.isEmpty()) {
        return
    }
    HudAnchor(HudAlignment.TOP_RIGHT) {
        Column(modifier = Modifier.gap(4f).alignItems(UiAlign.END, UiAlign.START)) {
            for (toast in ClientQuestToasts.toasts.toList()) {
                key(toast.id) {
                    ToastView(toast)
                }
            }
        }
    }
}

@Composable
private fun ToastView(toast: ClientQuestToasts.Toast) {
    val theme = LocalUiTheme.current
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(toast.id) {
        waitNanos(HOLD_NANOS)
        visible = false
        waitNanos(EXIT_NANOS)
        ClientQuestToasts.toasts.remove(toast)
    }
    AnimatedVisibility(visible = visible, durationMillis = EXIT_NANOS / 1_000_000L, slideY = -10f) {
        Row(
            modifier = Modifier
                .padding(8f, 5f)
                .gap(6f)
                .alignItems(UiAlign.START, UiAlign.CENTER)
                .borderRadius(6f)
                .background(0xE0161A22.toInt())
                .border(1f, withAlpha(theme.colors.accent, 0x70), 6f)
                .then(theme.elevation(2)),
        ) {
            Box(modifier = Modifier.size(UiLength.Px(3f), UiLength.Px(12f)).borderRadius(1.5f).background(theme.colors.accent).align(UiAlign.START, UiAlign.CENTER))
            RichText(toast.message, modifier = Modifier.foreground(theme.colors.text).textWrap(false))
        }
    }
}

private suspend fun waitNanos(nanos: Long) {
    val start = withFrameNanos { it }
    while (kotlin.coroutines.coroutineContext.isActive && withFrameNanos { it } - start < nanos) {
    }
}

private const val HOLD_NANOS = 4_000_000_000L
private const val EXIT_NANOS = 250_000_000L

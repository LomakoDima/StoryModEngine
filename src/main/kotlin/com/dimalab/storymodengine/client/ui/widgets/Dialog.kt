package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos

@Composable
fun Dialog(
    open: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    title: String,
    confirmText: String = "OK",
    cancelText: String = "Отмена",
    danger: Boolean = false,
    id: String? = null,
    modifier: Modifier = Modifier,
    content: UiContent = {},
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    var target by remember { mutableStateOf(0f) }
    LaunchedEffect(open) {
        if (open) {
            withFrameNanos { }
            target = 1f
        } else {
            target = 0f
        }
    }
    val progress by animateFloatAsState(target, durationMillis = DIALOG_MILLIS)
    if (!open && progress <= 0f) {
        return
    }

    Popup(
        alignment = UiPopupAlignment.CENTER,
        modal = true,
        dismissOnOutside = open,
        onDismiss = if (open) onDismiss else null,
        id = id,
    ) {
        Box(
            modifier = Modifier
                .size(UiLength.Percent(100f), UiLength.Percent(100f))
                .background(withAlpha(0xFF000000.toInt(), (BACKDROP_ALPHA * progress).toInt()))
                .onClick { if (open) onDismiss() },
        ) {
            Column(
                modifier = Modifier
                    .align(UiAlign.CENTER, UiAlign.CENTER)
                    .width(UiLength.Px(220f))
                    .padding(12f)
                    .gap(8f)
                    .background(colors.surface)
                    .border(1f, colors.border, theme.radius * 2f)
                    .then(theme.elevation(3))
                    .foreground(colors.text)
                    .opacity(progress)
                    .scale(0.94f + 0.06f * progress)
                    .onClick { } then modifier,
            ) {
                Text(title, modifier = Modifier.fontStyle(bold = true))
                Column(modifier = Modifier.gap(4f).foreground(colors.textMuted)) {
                    content()
                }
                Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(6f).alignItems(UiAlign.END, UiAlign.CENTER)) {
                    Button(cancelText, onClick = onDismiss, enabled = open, variant = UiButtonVariant.GHOST)
                    Button(
                        confirmText,
                        onClick = onConfirm,
                        enabled = open,
                        variant = if (danger) UiButtonVariant.DANGER else UiButtonVariant.PRIMARY,
                        modifier = Modifier.autoFocus(),
                    )
                }
            }
        }
    }
}

private const val DIALOG_MILLIS = 160L
private const val BACKDROP_ALPHA = 0x90

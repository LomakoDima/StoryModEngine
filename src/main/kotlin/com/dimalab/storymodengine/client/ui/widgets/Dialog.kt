package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos

enum class UiDialogSize(val width: Float) {
    SMALL(260f),
    MEDIUM(340f),
    LARGE(480f),
}

@Composable
fun Dialog(
    open: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    title: String,
    confirmText: String = "OK",
    cancelText: String? = "Отмена",
    danger: Boolean = false,
    size: UiDialogSize = UiDialogSize.SMALL,
    id: String? = null,
    modifier: Modifier = Modifier,
    content: UiContent = {},
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val metrics = theme.metrics
    var target by remember { mutableStateOf(0f) }
    var surfaceHeight by remember { mutableStateOf(220f) }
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
                .background(withAlpha(colors.scrim, ((colors.scrim ushr 24) * progress).toInt()))
                .onPlaced { rect -> surfaceHeight = rect.height }
                .onClick { if (open) onDismiss() },
        ) {
            Column(
                modifier = Modifier
                    .align(UiAlign.CENTER, UiAlign.CENTER)
                    .width(UiLength.Px(size.width))
                    .padding(UiSpacing.LG)
                    .gap(UiSpacing.MD)
                    .clip()
                    .then(theme.panel(level = 2, radius = UiRadius.LG, floating = true))
                    .foreground(colors.text)
                    .opacity(progress)
                    .scale(0.96f + 0.04f * progress)
                    .onClick { } then modifier,
            ) {
                Text(title, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.SUBTITLE))
                Column(
                    modifier = Modifier
                        .width(UiLength.Percent(100f))
                        .maxSize(maxHeight = (surfaceHeight * 0.6f).coerceAtLeast(120f))
                        .padding(0f, 0f, UiSpacing.MD, 0f)
                        .clip()
                        .scrollable()
                        .scrollbar()
                        .gap(UiSpacing.SM)
                        .textStyle(UiTextRole.BODY, colors.textMuted),
                ) {
                    content()
                }
                Row(
                    modifier = Modifier
                        .width(UiLength.Percent(100f))
                        .gap(UiSpacing.SM)
                        .alignItems(UiAlign.END, UiAlign.CENTER),
                ) {
                    if (cancelText != null) Button(cancelText, onClick = onDismiss, enabled = open, variant = UiButtonVariant.GHOST)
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

@Composable
fun ShortcutRow(label: String, keys: String, modifier: Modifier = Modifier) {
    val colors = LocalUiTheme.current.colors
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .gap(UiSpacing.LG)
            .alignItems(UiAlign.SPACE_BETWEEN, UiAlign.CENTER)
            .then(modifier),
    ) {
        Text(
            label,
            modifier = Modifier
                .grow(1f)
                .shrink()
                .textWrap(false)
                .textOverflow(UiTextOverflow.ELLIPSIS)
                .foreground(colors.text),
        )
        Text(
            keys,
            modifier = Modifier
                .textWrap(false)
                .align(UiAlign.END, UiAlign.CENTER)
                .foreground(colors.info),
        )
    }
}

private const val DIALOG_MILLIS = 160L

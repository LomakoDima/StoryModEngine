package com.dimalab.storymodengine.client.editor.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiRadius
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.UiThemeColors
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.elevation
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onHoverChange
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.common.logging.EngineLog

enum class NoticeKind(val icon: String) {
    INFO("info"),
    SUCCESS("check"),
    WARNING("warning"),
    ERROR("error"),
}

class EditorNotice(
    val id: Long,
    val kind: NoticeKind,
    val title: String,
    val message: String,
    val durationMillis: Long,
    val action: String?,
    val onAction: (() -> Unit)?,
) {
    var remaining by mutableStateOf(durationMillis.toFloat())
    var held by mutableStateOf(false)
}

object EditorNotifications {

    private const val LIMIT = 4
    private var nextId = 1L

    val items = mutableStateListOf<EditorNotice>()

    fun info(title: String, message: String = "", durationMillis: Long = 4000L) =
        push(NoticeKind.INFO, title, message, durationMillis, null, null)

    fun success(title: String, message: String = "", durationMillis: Long = 4000L) =
        push(NoticeKind.SUCCESS, title, message, durationMillis, null, null)

    fun warning(title: String, message: String = "", durationMillis: Long = 6000L) =
        push(NoticeKind.WARNING, title, message, durationMillis, null, null)

    fun error(title: String, message: String = "", durationMillis: Long = 9000L) =
        push(NoticeKind.ERROR, title, message, durationMillis, null, null)

    fun action(kind: NoticeKind, title: String, message: String, label: String, durationMillis: Long = 8000L, handler: () -> Unit) =
        push(kind, title, message, durationMillis, label, handler)

    fun push(
        kind: NoticeKind,
        title: String,
        message: String,
        durationMillis: Long,
        action: String?,
        handler: (() -> Unit)?,
    ): EditorNotice {
        val notice = EditorNotice(nextId++, kind, title, message, durationMillis.coerceAtLeast(600L), action, handler)
        items.add(notice)
        while (items.size > LIMIT) items.removeAt(0)
        when (kind) {
            NoticeKind.ERROR -> EngineLog.channel("Editor").error("{} {}", title, message)
            NoticeKind.WARNING -> EngineLog.channel("Editor").warn("{} {}", title, message)
            else -> Unit
        }
        return notice
    }

    fun dismiss(notice: EditorNotice) {
        items.remove(notice)
    }

    fun clear() {
        items.clear()
    }

    internal fun tick(deltaMillis: Float) {
        if (items.isEmpty()) return
        val expired = ArrayList<EditorNotice>(1)
        for (notice in items) {
            if (notice.held) continue
            notice.remaining -= deltaMillis
            if (notice.remaining <= 0f) expired += notice
        }
        for (notice in expired) items.remove(notice)
    }
}

@Composable
fun EditorNotificationLayer() {
    var last by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { now ->
                val delta = if (last == 0L) 0f else (now - last) / 1_000_000f
                last = now
                EditorNotifications.tick(delta.coerceIn(0f, 250f))
            }
        }
    }
    if (EditorNotifications.items.isEmpty()) return
    Column(
        modifier = Modifier
            .align(UiAlign.END, UiAlign.END)
            .padding(UiSpacing.MD)
            .gap(UiSpacing.SM),
    ) {
        for (notice in EditorNotifications.items.toList()) {
            NoticeCard(notice)
        }
    }
}

@Composable
private fun NoticeCard(notice: EditorNotice) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val accent = accentOf(notice.kind, colors)
    val progress = (notice.remaining / notice.durationMillis.toFloat()).coerceIn(0f, 1f)
    Column(
        modifier = Modifier
            .width(UiLength.Px(CARD_WIDTH))
            .gap(0f)
            .borderRadius(UiRadius.MD)
            .background(withAlpha(colors.surfaceOverlay, 0xF2))
            .border(1f, withAlpha(accent, 0x80), UiRadius.MD)
            .then(theme.elevation(3))
            .cursor(UiCursorShape.POINTER)
            .onHoverChange { notice.held = it }
            .onClick { EditorNotifications.dismiss(notice) },
    ) {
        Row(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .padding(UiSpacing.MD, UiSpacing.SM)
                .gap(UiSpacing.SM)
                .alignItems(UiAlign.START, UiAlign.START),
        ) {
            Box(
                modifier = Modifier
                    .size(UiLength.Px(ICON_BOX), UiLength.Px(ICON_BOX))
                    .borderRadius(UiRadius.SM)
                    .background(withAlpha(accent, 0x30)),
            ) {
                Icon(notice.kind.icon, theme.metrics.icon + 2f, accent, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER))
            }
            Column(modifier = Modifier.grow(1f).gap(2f)) {
                Text(
                    notice.title,
                    modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.SUBTITLE).textOverflow(UiTextOverflow.ELLIPSIS),
                )
                if (notice.message.isNotEmpty()) {
                    Text(
                        notice.message,
                        modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.BODY).foreground(colors.textMuted),
                    )
                }
                if (notice.action != null) {
                    Text(
                        notice.action,
                        modifier = Modifier
                            .textWrap(false)
                            .textStyle(UiTextRole.BODY_STRONG)
                            .foreground(accent)
                            .padding(UiSpacing.XXS, 0f)
                            .cursor(UiCursorShape.POINTER)
                            .hovered { foreground(colors.text) }
                            .onClick {
                                notice.onAction?.invoke()
                                EditorNotifications.dismiss(notice)
                            },
                    )
                }
            }
            Icon("close", theme.metrics.icon, colors.textDisabled)
        }
        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Px(3f)).background(withAlpha(accent, 0x22))) {
            Box(modifier = Modifier.size(UiLength.Percent(progress * 100f), UiLength.Px(3f)).background(withAlpha(accent, 0xC0)))
        }
    }
}

private fun accentOf(kind: NoticeKind, colors: UiThemeColors): Int = when (kind) {
    NoticeKind.INFO -> colors.accent
    NoticeKind.SUCCESS -> 0xFF6BD68A.toInt()
    NoticeKind.WARNING -> 0xFFF0B84A.toInt()
    NoticeKind.ERROR -> colors.danger
}

private const val CARD_WIDTH = 288f
private const val ICON_BOX = 26f

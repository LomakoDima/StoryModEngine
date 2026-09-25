package com.dimalab.storymodengine.client.editor.viewport

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.editor.panels.outlinerName
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Canvas
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.Tooltip
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiPopupAlignment
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.inputTransparent
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.position
import com.dimalab.storymodengine.client.ui.shadow
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import kotlinx.coroutines.isActive
import java.util.Locale

private data class PreviewInfo(val id: Int, val name: String, val fov: Double)

@Composable
fun CameraPreviewOverlay() {
    val colors = LocalUiTheme.current.colors
    var info by remember { mutableStateOf<PreviewInfo?>(null) }
    LaunchedEffect(Unit) {
        while (isActive) {
            withFrameNanos { }
            val actor = CameraPreview.camera()
            val next = actor?.let { PreviewInfo(it.id, outlinerName(it), CameraPreview.fovOf(it)) }
            if (next != info) info = next
        }
    }
    val current = info ?: return
    val width = (EditorViewport.rect.width * CameraPreview.size.fraction).coerceAtLeast(120f)
    val height = width / CameraPreview.aspect()
    val pinned = CameraPreview.pinnedId == current.id

    Column(
        modifier = Modifier
            .align(UiAlign.END, UiAlign.END)
            .position(-8f, -8f)
            .width(UiLength.Px(width + 4f))
            .padding(2f)
            .gap(2f)
            .borderRadius(4f)
            .background(withAlpha(0xFF14171C.toInt(), 0xEC))
            .border(1f, withAlpha(colors.accent, 0x90), 4f)
            .shadow(0f, 3f, 10f, 0f, 0x70000000),
    ) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).padding(3f, 1f).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Icon("camera", 10f, 0xFF8FB8FF.toInt())
            Text(current.name, modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS))
            Text(String.format(Locale.ROOT, "FOV %.0f°", current.fov), modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
            PreviewButton(if (pinned) "Открепить" else "Закрепить эту камеру", if (pinned) "pin" else "pin", pinned) {
                CameraPreview.pinnedId = if (pinned) null else current.id
            }
            PreviewButton("Сетка третей", "grid_view", CameraPreview.thirds) { CameraPreview.thirds = !CameraPreview.thirds }
            PreviewButton("Размер: ${CameraPreview.size.title}", "scale", false) {
                val values = CameraPreviewSize.values()
                CameraPreview.size = values[(CameraPreview.size.ordinal + 1) % values.size]
            }
            PreviewButton("Смотреть через камеру", "focus", false) { CameraPreview.lookThrough() }
            PreviewButton("Скрыть предпросмотр", "close", false) { CameraPreview.toggle() }
        }
        Box(
            modifier = Modifier
                .size(UiLength.Px(width), UiLength.Px(height))
                .borderRadius(2f)
                .background(0xFF000000.toInt())
                .inputTransparent(),
        ) {
            when {
                CameraPreview.blockedByShaders -> Text(
                    "Предпросмотр недоступен при активном шейдерпаке",
                    modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).padding(6f).foreground(colors.textMuted),
                )
                !CameraPreview.frameReady -> Text("…", modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).foreground(colors.textMuted))
                else -> Canvas(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
                    texture(CameraPreview.textureId(), 0f, 0f, width, height, 0f, 1f, 1f, 0f)
                    if (CameraPreview.thirds) {
                        val line = 0x80FFFFFF.toInt()
                        for (i in 1..2) {
                            rect(width * i / 3f, 0f, 0.6f, height, line)
                            rect(0f, height * i / 3f, width, 0.6f, line)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewButton(tooltip: String, icon: String, active: Boolean, onClick: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Tooltip(tooltip, delayMillis = 350L, alignment = UiPopupAlignment.ABOVE_END) {
        Box(
            modifier = Modifier
                .padding(2f)
                .borderRadius(2f)
                .background(if (active) withAlpha(colors.accent, 0xA0) else 0)
                .cursor(UiCursorShape.POINTER)
                .hovered { background(colors.surfaceHover) }
                .onClick { onClick() },
        ) {
            Icon(icon, 9f, colors.text)
        }
    }
}

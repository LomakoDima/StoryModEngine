package com.dimalab.storymodengine.client.editor.cutscene

import androidx.compose.runtime.Composable
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.NumberField
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.timeline.ClipLane
import com.dimalab.storymodengine.client.ui.timeline.TrackClip
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.minecraftforge.registries.ForgeRegistries
import java.util.Locale

@Composable
fun CutsceneClipInspector(session: CutsceneSession, lane: ClipLane, clip: TrackClip) {
    val colors = LocalUiTheme.current.colors
    val kind = ClipKind.of(lane.id) ?: return
    session.document.revision
    val json = CutsceneClips.element(session.document.root, clip.id) ?: return
    val id = clip.id
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Icon(kind.icon, 10f, kind.color)
        Text(kind.title, modifier = Modifier.grow(1f).textStyle(UiTextRole.BODY_STRONG, colors.accent).textOverflow(UiTextOverflow.ELLIPSIS))
    }
    if (kind.instant) {
        NumberRow("Время, с", CutsceneJson.number(json, "tick", 0f), 0.05, 3) { session.setClipField(id, "tick", it) }
    } else {
        NumberRow("Начало, с", CutsceneJson.number(json, "start", 0f), 0.05, 3) { session.setClipField(id, "start", it.coerceAtLeast(0f)) }
        NumberRow("Длительность, с", CutsceneJson.number(json, "duration", 1f), 0.05, 3) { session.setClipField(id, "duration", it.coerceAtLeast(0.05f)) }
    }
    when (kind) {
        ClipKind.SUBTITLES -> {
            TextRow("Текст", CutsceneJson.string(json, "text", ""), multiline = true) { session.setClipField(id, "text", it) }
            TextRow("Говорящий", CutsceneJson.string(json, "speaker", "")) { session.setClipField(id, "speaker", it.ifBlank { null }) }
            TextRow("Цвет", CutsceneJson.string(json, "color", "#FFFFFF")) { session.setClipField(id, "color", it) }
            Label("Положение")
            val position = CutsceneJson.string(json, "position", "BOTTOM").uppercase(Locale.ROOT)
            Dropdown(
                options = listOf("BOTTOM", "TOP"),
                selected = position,
                onSelect = { session.setClipField(id, "position", it, merge = false) },
                label = { if (it == "TOP") "Сверху" else "Снизу" },
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            NumberRow("Появление, с", CutsceneJson.number(json, "fadeIn", 0f), 0.05, 2) { session.setClipField(id, "fadeIn", it.coerceAtLeast(0f)) }
            NumberRow("Исчезание, с", CutsceneJson.number(json, "fadeOut", 0f), 0.05, 2) { session.setClipField(id, "fadeOut", it.coerceAtLeast(0f)) }
        }
        ClipKind.SOUNDS -> {
            val sound = CutsceneJson.string(json, "sound", "")
            TextRow("Звуковое событие", sound) { session.setClipField(id, "sound", it) }
            val known = net.minecraft.resources.ResourceLocation.tryParse(sound)?.let { ForgeRegistries.SOUND_EVENTS.containsKey(it) } == true
            if (!known) {
                for (suggestion in soundSuggestions(sound)) {
                    Suggestion(suggestion) { session.setClipField(id, "sound", suggestion, merge = false) }
                }
            }
            NumberRow("Громкость", CutsceneJson.number(json, "volume", 1f), 0.05, 2) { session.setClipField(id, "volume", it.coerceAtLeast(0f)) }
            NumberRow("Высота тона", CutsceneJson.number(json, "pitch", 1f), 0.05, 2) { session.setClipField(id, "pitch", it.coerceIn(0.1f, 4f)) }
            val position = json.get("position")?.takeIf { it.isJsonObject }?.asJsonObject
            Checkbox(position != null, { on ->
                session.setClipField(id, "position", if (on) objectPoint(0f, 1f, 0f) else null, merge = false)
            }, label = "Звучит в точке сцены")
            if (position != null) {
                for (axis in listOf("x", "y", "z")) {
                    NumberRow(axis.uppercase(Locale.ROOT), CutsceneJson.number(position, axis, 0f), 0.25, 2) { value ->
                        val next = position.deepCopy()
                        next.addProperty(axis, value)
                        session.setClipField(id, "position", next)
                    }
                }
            }
        }
        ClipKind.FADES -> {
            TextRow("Цвет", CutsceneJson.string(json, "color", "#000000")) { session.setClipField(id, "color", it) }
            NumberRow("Непрозрачность от", CutsceneJson.number(json, "from", 0f), 0.05, 2) { session.setClipField(id, "from", it.coerceIn(0f, 1f)) }
            NumberRow("Непрозрачность до", CutsceneJson.number(json, "to", 1f), 0.05, 2) { session.setClipField(id, "to", it.coerceIn(0f, 1f)) }
        }
        ClipKind.VFX -> {
            val action = CutsceneJson.string(json, "action", "play").lowercase(Locale.ROOT)
            Label("Действие")
            Dropdown(
                options = listOf("play", "stop", "param", "color"),
                selected = action,
                onSelect = { session.setClipField(id, "action", it, merge = false) },
                label = {
                    when (it) {
                        "play" -> "Запустить"
                        "stop" -> "Остановить"
                        "param" -> "Параметр"
                        else -> "Цвет"
                    }
                },
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            TextRow("Имя экземпляра", CutsceneJson.string(json, "name", "")) { session.setClipField(id, "name", it) }
            if (action == "play") {
                val effects = com.dimalab.storymodengine.client.vfx.compile.VfxRegistry.ids().map { it.toString() }.sorted()
                val effect = CutsceneJson.string(json, "effect", "")
                Label("Эффект")
                Dropdown(
                    options = if (effect.isNotBlank() && effect !in effects) effects + effect else effects,
                    selected = effect.ifBlank { null },
                    onSelect = { session.setClipField(id, "effect", it, merge = false) },
                    placeholder = "Выбрать эффект",
                    modifier = Modifier.width(UiLength.Percent(100f)),
                )
                val position = json.get("position")?.takeIf { it.isJsonArray }?.asJsonArray
                for ((axis, label) in listOf(0 to "X", 1 to "Y", 2 to "Z")) {
                    val current = position?.takeIf { it.size() > axis }?.get(axis)?.asFloat ?: 0f
                    NumberRow("Позиция $label", current, 0.25, 2) { value ->
                        val next = JsonArray()
                        for (index in 0..2) {
                            next.add(if (index == axis) value else position?.takeIf { it.size() > index }?.get(index)?.asFloat ?: 0f)
                        }
                        session.setClipField(id, "position", next)
                    }
                }
                Checkbox(json.get("follow")?.asBoolean ?: true, { session.setClipField(id, "follow", it, merge = false) }, label = "Следовать за якорем")
            }
            if (action == "param" || action == "color") {
                TextRow("Параметр", CutsceneJson.string(json, "param", "")) { session.setClipField(id, "param", it) }
                NumberRow("Значение", CutsceneJson.number(json, "value", 0f), 0.05, 3) { session.setClipField(id, "value", it) }
            }
        }
        ClipKind.POSTFX -> {
            val presets = com.dimalab.storymodengine.client.postfx.PostFxPresets.all()
            val preset = CutsceneJson.string(json, "preset", "")
            Label("Пресет")
            Dropdown(
                options = presets.map { it.id.toString() }.let { if (preset.isNotBlank() && preset !in it) it + preset else it },
                selected = preset.ifBlank { null },
                onSelect = { session.setClipField(id, "preset", it, merge = false) },
                label = { value -> presets.firstOrNull { it.id.toString() == value }?.title ?: value },
                placeholder = "Выбрать пресет",
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            NumberRow("Сила", CutsceneJson.number(json, "strength", 1f), 0.05, 2) { session.setClipField(id, "strength", it.coerceIn(0f, 1f)) }
        }
        ClipKind.VIDEOS -> {
            val videos = com.dimalab.storymodengine.client.video.VideoSources.assetIds().map { it.toString() }
            val video = CutsceneJson.string(json, "video", "")
            Label("Видео")
            Dropdown(
                options = videos.let { if (video.isNotBlank() && video !in it) it + video else it },
                selected = video.ifBlank { null },
                onSelect = { session.setClipField(id, "video", it, merge = false) },
                label = { value -> value.substringAfter(':').removePrefix("videos/") },
                placeholder = "Выбрать видео",
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            val info = video.takeIf { it.isNotBlank() }
                ?.let { com.dimalab.storymodengine.client.video.VideoSource.parse(it) }
                ?.let { com.dimalab.storymodengine.client.video.VideoThumbnails.info(it) }
            if (info != null) {
                Text(
                    info.summary(),
                    modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
                )
                Button("Длина клипа по видео", {
                    val offset = CutsceneJson.number(json, "offset", 0f)
                    session.setClipField(id, "duration", CutsceneSession.round((info.duration.toFloat() - offset).coerceAtLeast(0.05f), 1000f), merge = false)
                }, variant = UiButtonVariant.GHOST, icon = "video")
            }
            NumberRow("Начать с, с", CutsceneJson.number(json, "offset", 0f), 0.1, 2) { session.setClipField(id, "offset", it.coerceAtLeast(0f)) }
            NumberRow("Громкость", CutsceneJson.number(json, "volume", 1f), 0.05, 2) { session.setClipField(id, "volume", it.coerceIn(0f, 1f)) }
            NumberRow("Непрозрачность", CutsceneJson.number(json, "opacity", 1f), 0.05, 2) { session.setClipField(id, "opacity", it.coerceIn(0f, 1f)) }
            NumberRow("Появление, с", CutsceneJson.number(json, "fadeIn", 0f), 0.05, 2) { session.setClipField(id, "fadeIn", it.coerceAtLeast(0f)) }
            NumberRow("Исчезание, с", CutsceneJson.number(json, "fadeOut", 0f), 0.05, 2) { session.setClipField(id, "fadeOut", it.coerceAtLeast(0f)) }
            val fits = listOf("contain", "cover", "fill")
            Label("Вписывание")
            Dropdown(
                options = fits,
                selected = CutsceneJson.string(json, "fit", "contain"),
                onSelect = { session.setClipField(id, "fit", it, merge = false) },
                label = { value -> when (value) { "cover" -> "Заполнить с обрезкой"; "fill" -> "Растянуть"; else -> "Целиком (с полями)" } },
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
        }
        ClipKind.TAKES -> TakeClipInspector(session, id, json)
        ClipKind.MARKERS -> {
            TextRow("Имя маркера", CutsceneJson.string(json, "name", "")) { session.setClipField(id, "name", it) }
            Text(
                "Маркер — точка для перехода и пропуска: /sme cutscene jumpto <имя>",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
    }
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS)) {
        Button("Дублировать", { session.timeline.onClipDuplicate?.invoke(lane, clip) }, variant = UiButtonVariant.GHOST, icon = "duplicate")
        Button("Удалить", { session.timeline.onClipRemove?.invoke(lane, clip) }, variant = UiButtonVariant.DANGER, icon = "delete")
    }
}

private fun objectPoint(x: Float, y: Float, z: Float): JsonObject {
    val json = JsonObject()
    json.addProperty("x", x)
    json.addProperty("y", y)
    json.addProperty("z", z)
    return json
}

private fun soundSuggestions(query: String): List<String> {
    val needle = query.trim().lowercase(Locale.ROOT)
    if (needle.length < 2) return emptyList()
    return ForgeRegistries.SOUND_EVENTS.keys.asSequence()
        .map { it.toString() }
        .filter { it.contains(needle) }
        .sorted()
        .take(6)
        .toList()
}

@Composable
private fun Label(text: String) {
    Text(text, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, LocalUiTheme.current.colors.textMuted))
}

@Composable
private fun NumberRow(label: String, value: Float, step: Double, decimals: Int, onChange: (Float) -> Unit) {
    Label(label)
    NumberField(
        value.toDouble(),
        { onChange(it.toFloat()) },
        step = step,
        decimals = decimals,
        modifier = Modifier.width(UiLength.Percent(100f)),
    )
}

@Composable
private fun TextRow(label: String, value: String, multiline: Boolean = false, onChange: (String) -> Unit) {
    Label(label)
    TextField(
        value,
        { onChange(it) },
        singleLine = !multiline,
        maxLines = if (multiline) 4 else 1,
        modifier = Modifier.width(UiLength.Percent(100f)),
    )
}

@Composable
private fun Suggestion(text: String, onPick: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Box(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(4f, 1f)
            .borderRadius(2f)
            .background(withAlpha(0xFF000000.toInt(), 0x50))
            .cursor(UiCursorShape.POINTER)
            .hovered { background(colors.surfaceHover) }
            .onClick { onPick() },
    ) {
        Text(text, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).textOverflow(UiTextOverflow.ELLIPSIS))
    }
}

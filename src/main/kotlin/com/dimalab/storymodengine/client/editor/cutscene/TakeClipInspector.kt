package com.dimalab.storymodengine.client.editor.cutscene

import androidx.compose.runtime.Composable
import com.dimalab.storymodengine.client.replay.ReplayRecorder
import com.dimalab.storymodengine.client.replay.TakeLibrary
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.NumberField
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.width
import com.google.gson.JsonObject
import java.text.SimpleDateFormat
import java.util.Date

@Composable
internal fun TakeClipInspector(session: CutsceneSession, id: String, json: JsonObject) {
    val colors = LocalUiTheme.current.colors
    val takes = TakeLibrary.ids().map { it.toString() }
    val take = CutsceneJson.string(json, "take", "")
    TakeLabel("Запись")
    Dropdown(
        options = takes.let { if (take.isNotBlank() && take !in it) it + take else it },
        selected = take.ifBlank { null },
        onSelect = { picked ->
            session.setClipField(id, "take", picked, merge = false)
            TakeLibrary.parse(picked)?.let { TakeLibrary.summary(it) }?.let { summary ->
                session.setClipField(id, "pivot", TakeClipJson.pivot(summary.header), merge = false)
                session.setClipField(id, "excluded", null, merge = false)
            }
        },
        label = { value -> value.substringAfter(':').removePrefix("replays/").removeSuffix(".smereplay") },
        placeholder = if (takes.isEmpty()) "Записей нет — F9 в игре" else "Выбрать запись",
        modifier = Modifier.width(UiLength.Percent(100f)),
    )
    val location = TakeLibrary.parse(take)
    val summary = location?.let { TakeLibrary.summary(it) }
    if (location != null && summary == null) {
        Text(
            "Запись не читается: ${TakeLibrary.summaryError(location) ?: "файл не найден"}",
            modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.danger),
        )
    }
    if (summary != null) {
        val header = summary.header
        val date = if (header.recordedAt > 0) SimpleDateFormat("dd.MM.yyyy HH:mm").format(Date(header.recordedAt)) else "?"
        Text(
            "${ReplayRecorder.format(header.durationTicks)} · актёров ${summary.actors.size} · ${header.recorder} · $date",
            modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
        )
        Button("Длина клипа по записи", {
            val offset = CutsceneJson.number(json, "offset", 0f)
            session.setClipField(id, "duration", CutsceneSession.round((header.durationTicks / 20f - offset).coerceAtLeast(0.05f), 1000f), merge = false)
        }, variant = UiButtonVariant.GHOST, icon = "replay")
    }
    TakeNumberRow("Начать с, с", CutsceneJson.number(json, "offset", 0f), 0.05, 2) { session.setClipField(id, "offset", it.coerceAtLeast(0f)) }
    TakeLabel("Размещение")
    Dropdown(
        options = listOf("world", "origin"),
        selected = CutsceneJson.string(json, "placement", "world"),
        onSelect = { value ->
            if (value == "origin" && json.get("pivot")?.isJsonObject != true && summary != null) {
                session.setClipField(id, "pivot", TakeClipJson.pivot(summary.header), merge = false)
            }
            session.setClipField(id, "placement", value, merge = false)
        },
        label = { value -> if (value == "origin") "От начала координат катсцены" else "На месте записи" },
        modifier = Modifier.width(UiLength.Percent(100f)),
    )
    Checkbox(json.get("blocks")?.asBoolean ?: true, { session.setClipField(id, "blocks", it, merge = false) }, label = "Изменения блоков")
    Checkbox(json.get("sounds")?.asBoolean ?: true, { session.setClipField(id, "sounds", it, merge = false) }, label = "Звуки")
    Checkbox(json.get("particles")?.asBoolean ?: true, { session.setClipField(id, "particles", it, merge = false) }, label = "Частицы")
    Checkbox(json.get("environment")?.asBoolean ?: false, { session.setClipField(id, "environment", it, merge = false) }, label = "Время суток и погода записи")
    Checkbox(json.get("hideLive")?.asBoolean ?: true, { session.setClipField(id, "hideLive", it, merge = false) }, label = "Скрыть живых в зоне записи")
    TakeNumberRow("Громкость", CutsceneJson.number(json, "volume", 1f), 0.05, 2) { session.setClipField(id, "volume", it.coerceIn(0f, 2f)) }
    if (summary != null && summary.actors.isNotEmpty()) {
        TakeLabel("Камера за актёром")
        Dropdown(
            options = summary.actors.map { it.id.toString() },
            selected = TakeCamera.actor.takeIf { a -> summary.actors.any { it.id == a } }?.toString(),
            onSelect = { TakeCamera.actor = it.toInt() },
            label = { value -> summary.actors.firstOrNull { it.id.toString() == value }?.let { if (it.player) "${it.label} (игрок)" else it.label } ?: value },
            placeholder = "Главный актёр",
            modifier = Modifier.width(UiLength.Percent(100f)),
        )
        OperatorStylePicker(TakeCamera.style) { TakeCamera.style = it }
        TakeNumberRow("Дистанция, блоков", TakeCamera.distance, 0.5, 1) { TakeCamera.distance = it.coerceIn(1.5f, 30f) }
        Button(
            "Поставить камеру в кадр ${session.selectedShot + 1}",
            { TakeCamera.apply(session, id) },
            variant = UiButtonVariant.GHOST, icon = "camera",
        )
        TakeLabel("Актёры записи")
        val excluded = TakeClipJson.excluded(json)
        for (actor in summary.actors) {
            val title = if (actor.player) "${actor.label} (игрок)" else "${actor.label} · ${actor.type.substringAfter(':')}"
            val baked = CastBake.bakedActor(session.document.root, take, actor.id)
            if (baked) {
                Text("$title — запечён в ключи", modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.accent))
                Button("Снять запекание", { CastBake.unbake(session, take, actor.id) }, variant = UiButtonVariant.GHOST, icon = "keyframe_delete")
            } else {
                Checkbox(actor.id !in excluded, { included ->
                    val next = if (included) excluded - actor.id else excluded + actor.id
                    session.setClipField(id, "excluded", TakeClipJson.excludedJson(next), merge = false)
                }, label = title)
                Button("Запечь в ключи", { CastBake.bake(session, id, actor.id) }, variant = UiButtonVariant.GHOST, icon = "keyframe_add")
            }
        }
    }
}

@Composable
private fun TakeLabel(text: String) {
    Text(text, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, LocalUiTheme.current.colors.textMuted))
}

@Composable
private fun TakeNumberRow(label: String, value: Float, step: Double, decimals: Int, onChange: (Float) -> Unit) {
    TakeLabel(label)
    NumberField(value.toDouble(), { onChange(it.toFloat()) }, step = step, decimals = decimals, modifier = Modifier.width(UiLength.Percent(100f)))
}

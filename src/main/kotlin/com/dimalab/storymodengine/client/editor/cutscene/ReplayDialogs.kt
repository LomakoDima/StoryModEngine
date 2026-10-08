package com.dimalab.storymodengine.client.editor.cutscene

import androidx.compose.runtime.Composable
import com.dimalab.storymodengine.client.replay.OperatorStyle
import com.dimalab.storymodengine.client.replay.ReplayCutscenes
import com.dimalab.storymodengine.client.replay.ReplayRecordFlow
import com.dimalab.storymodengine.client.replay.ReplayRecorder
import com.dimalab.storymodengine.client.replay.TakeLibrary
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dialog
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.NumberField
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.UiDialogSize
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.autoFocus
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.width

@Composable
fun ReplayDialogs() {
    RecordTakeDialog()
    CreateFromTakeDialog()
}

@Composable
private fun Caption(text: String) {
    Text(text, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, LocalUiTheme.current.colors.textMuted))
}

@Composable
private fun RecordTakeDialog() {
    val flow = ReplayRecordFlow
    val colors = LocalUiTheme.current.colors
    Dialog(
        open = flow.dialogOpen,
        onDismiss = { flow.dialogOpen = false },
        onConfirm = { flow.confirm() },
        title = "Новая запись",
        confirmText = "Начать запись",
        size = UiDialogSize.MEDIUM,
    ) {
        Column(modifier = Modifier.gap(UiSpacing.SM).width(UiLength.Percent(100f))) {
            Caption("Название")
            TextField(
                flow.name,
                { flow.name = it },
                placeholder = "например, boss_fight_take1",
                onSubmit = { flow.confirm() },
                modifier = Modifier.width(UiLength.Percent(100f)).autoFocus(),
            )
            val file = flow.fileName()
            Caption("Файл: replays/$file.smereplay в SME Project" + if (flow.exists()) " — уже есть, будет перезаписан" else "")
            Caption("Радиус записи, блоков")
            NumberField(
                flow.radius.toDouble(),
                { flow.radius = it.toFloat().coerceIn(8f, 256f) },
                step = 4.0,
                decimals = 0,
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            Checkbox(flow.countdown, { flow.countdown = it }, label = "Отсчёт 3 секунды перед началом")
            if (flow.cutsceneOpen) {
                Checkbox(flow.addToCutscene, { flow.addToCutscene = it }, label = "Положить запись в открытую катсцену (на позицию курсора)")
            }
            Text(
                "Редактор закроется, запись пойдёт с вашего игрока. F9 — остановить и сохранить, после этого редактор откроется снова.",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.text),
            )
        }
    }
}

@Composable
private fun CreateFromTakeDialog() {
    val flow = ReplayCutscenes
    val take = flow.dialogTake
    Dialog(
        open = take != null,
        onDismiss = { flow.dialogTake = null },
        onConfirm = { flow.confirmDialog() },
        title = "Катсцена из записи",
        confirmText = "Создать",
        size = UiDialogSize.MEDIUM,
    ) {
        Column(modifier = Modifier.gap(UiSpacing.SM).width(UiLength.Percent(100f))) {
            val actors = take?.let { TakeLibrary.summary(it)?.actors }.orEmpty()
            Caption("За кем следит камера")
            Dropdown(
                options = actors.map { it.id.toString() },
                selected = flow.dialogActor.takeIf { it >= 0 }?.toString(),
                onSelect = { flow.dialogActor = it.toInt() },
                label = { value -> actors.firstOrNull { it.id.toString() == value }?.let { if (it.player) "${it.label} (игрок)" else it.label } ?: value },
                placeholder = "Главный актёр",
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            Caption("Как снимает камера")
            OperatorStylePicker(flow.dialogStyle) { flow.dialogStyle = it }
            Caption("Дистанция, блоков")
            NumberField(
                flow.dialogDistance.toDouble(),
                { flow.dialogDistance = it.toFloat().coerceIn(1.5f, 30f) },
                step = 0.5,
                decimals = 1,
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
            Caption(
                "Камера ставится ключами по всей записи: следует за актёром, сглажена и обходит стены — если путь " +
                    "заслоняют блоки, она заходит с другой стороны или подходит ближе. Ключи потом можно править.",
            )
        }
    }
}

@Composable
internal fun OperatorStylePicker(style: OperatorStyle, onChange: (OperatorStyle) -> Unit) {
    Dropdown(
        options = OperatorStyle.entries.map { it.id },
        selected = style.id,
        onSelect = { onChange(OperatorStyle.of(it)) },
        label = { OperatorStyle.of(it).title },
        modifier = Modifier.width(UiLength.Percent(100f)),
    )
}

internal fun recordFormat(ticks: Int): String = ReplayRecorder.format(ticks)

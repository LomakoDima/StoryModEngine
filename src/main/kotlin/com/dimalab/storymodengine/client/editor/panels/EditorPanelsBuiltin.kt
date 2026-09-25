package com.dimalab.storymodengine.client.editor.panels

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.api.logging.LogLevel
import com.dimalab.storymodengine.client.editor.EditorLogBuffer
import com.dimalab.storymodengine.client.editor.EditorSelection
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.CollapsibleSection
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.LazyColumn
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.SegmentedControl
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.items
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.rememberLazyListState
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.common.entity.custom.ModelEntity
import com.dimalab.storymodengine.common.entity.npc.NpcEntity
import com.dimalab.storymodengine.common.logging.EngineLogRecord
import kotlinx.coroutines.isActive
import net.minecraft.client.Minecraft
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraftforge.registries.ForgeRegistries
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt

private val TIME_FORMAT = ThreadLocal.withInitial { SimpleDateFormat("HH:mm:ss", Locale.ROOT) }

@Composable
fun ConsolePanel() {
    val colors = LocalUiTheme.current.colors
    var records by remember { mutableStateOf(EditorLogBuffer.snapshot()) }
    var seenVersion by remember { mutableStateOf(EditorLogBuffer.version) }
    var levelFilter by remember { mutableStateOf(0) }
    var channel by remember { mutableStateOf("Все каналы") }
    var search by remember { mutableStateOf("") }
    var autoscroll by remember { mutableStateOf(true) }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        while (isActive) {
            withFrameNanos { }
            EditorLogBuffer.markSeen()
            val version = EditorLogBuffer.version
            if (version != seenVersion) {
                seenVersion = version
                records = EditorLogBuffer.snapshot()
            }
        }
    }

    val channels = remember(records) { listOf("Все каналы") + records.map { it.channel() }.distinct().sorted() }
    val filtered = remember(records, levelFilter, channel, search) {
        records.filter { record ->
            val levelOk = when (levelFilter) {
                1 -> record.level() == LogLevel.INFO || record.level() == LogLevel.SUCCESS
                2 -> record.level() == LogLevel.WARNING
                3 -> record.level() == LogLevel.ERROR
                else -> true
            }
            levelOk && (channel == "Все каналы" || record.channel() == channel) &&
                (search.isBlank() || record.message().contains(search, ignoreCase = true))
        }
    }

    LaunchedEffect(filtered.size, autoscroll) {
        if (autoscroll && filtered.isNotEmpty()) {
            listState.scrollToIndex(filtered.lastIndex, animated = false)
        }
    }

    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(4f).gap(3f)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            SegmentedControl(listOf("Все", "Info", "Warn", "Error"), levelFilter, { levelFilter = it }, segmentWidth = 34f)
            Dropdown(channels, channel, { channel = it }, modifier = Modifier.width(UiLength.Px(96f)))
            TextField(search, { search = it }, placeholder = "Поиск…", modifier = Modifier.width(UiLength.Px(90f)))
            Checkbox(autoscroll, { autoscroll = it }, label = "Автопрокрутка")
            Button("Очистить", { EditorLogBuffer.clear() }, variant = UiButtonVariant.GHOST)
            Text("${filtered.size} / ${records.size}", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        }
        LazyColumn(state = listState, modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).background(withAlpha(0xFF000000.toInt(), 0x40)).borderRadius(3f)) {
            items(filtered) { record -> ConsoleRow(record) }
        }
        ConsoleCommandBar()
    }
}

@Composable
private fun ConsoleRow(record: EngineLogRecord) {
    val colors = LocalUiTheme.current.colors
    val levelColor = when (record.level()) {
        LogLevel.TRACE, LogLevel.DEBUG -> colors.textMuted
        LogLevel.INFO -> 0xFF8FB8FF.toInt()
        LogLevel.SUCCESS -> 0xFF6BD68A.toInt()
        LogLevel.WARNING -> 0xFFF0B84A.toInt()
        LogLevel.ERROR -> colors.danger
    }
    val messageColor = when (record.level()) {
        LogLevel.WARNING -> 0xFFF0CF8A.toInt()
        LogLevel.ERROR -> 0xFFFF9A96.toInt()
        LogLevel.SUCCESS -> 0xFFA6EBB9.toInt()
        else -> colors.text
    }
    val time = TIME_FORMAT.get().format(Date(record.timeMillis()))
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(3f, 1f)
            .gap(4f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(colors.surfaceHover) }
            .onClick { Minecraft.getInstance().keyboardHandler.clipboard = "[$time] [${levelLabel(record.level())}] [${record.channel()}] ${record.message()}" },
    ) {
        Text(time, modifier = Modifier.width(UiLength.Px(TIME_WIDTH)).textOverflow(UiTextOverflow.CLIP).foreground(colors.textMuted))
        Box(modifier = Modifier.width(UiLength.Px(LEVEL_WIDTH))) {
            Text(levelLabel(record.level()), modifier = Modifier.textWrap(false).foreground(levelColor))
        }
        Text(record.channel(), modifier = Modifier.width(UiLength.Px(CHANNEL_WIDTH)).textOverflow(UiTextOverflow.ELLIPSIS).foreground(colors.textMuted))
        Text(record.message(), modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS).foreground(messageColor))
    }
}

private fun levelLabel(level: LogLevel): String = when (level) {
    LogLevel.TRACE -> "TRACE"
    LogLevel.DEBUG -> "DEBUG"
    LogLevel.INFO -> "INFO"
    LogLevel.SUCCESS -> "OK"
    LogLevel.WARNING -> "WARN"
    LogLevel.ERROR -> "ERROR"
}

private fun displayName(entity: Entity): String = outlinerName(entity)

private fun typeName(entity: Entity): String = ForgeRegistries.ENTITY_TYPES.getKey(entity.type)?.toString() ?: entity.type.descriptionId

private data class PropertyLine(val label: String, val value: String)

@Composable
fun PropertiesPanel() {
    com.dimalab.storymodengine.client.editor.props.DetailsPanel()
}
@Composable
private fun SelectionTools() {
    val colors = LocalUiTheme.current.colors
    val count = EditorSelection.count
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).padding(5f).borderRadius(4f).background(withAlpha(colors.accent, 0x22))) {
        Text("Выбрано: $count", modifier = Modifier.textStyle(UiTextRole.SUBTITLE).textWrap(false))
        Text("Ниже — свойства активного объекта; гизмо двигает всю группу", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        for (axis in listOf(net.minecraft.core.Direction.Axis.X, net.minecraft.core.Direction.Axis.Y, net.minecraft.core.Direction.Axis.Z)) {
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Text(axis.name, modifier = Modifier.width(UiLength.Px(12f)).textWrap(false).foreground(colors.textMuted))
                for (edge in com.dimalab.storymodengine.client.editor.history.AlignEdge.values()) {
                    val label = when (edge) {
                        com.dimalab.storymodengine.client.editor.history.AlignEdge.MIN -> "Мин"
                        com.dimalab.storymodengine.client.editor.history.AlignEdge.CENTER -> "Центр"
                        com.dimalab.storymodengine.client.editor.history.AlignEdge.MAX -> "Макс"
                    }
                    Button(label, { com.dimalab.storymodengine.client.editor.history.EditorAlign.align(axis, edge) }, variant = UiButtonVariant.GHOST)
                }
                if (axis != net.minecraft.core.Direction.Axis.Y) {
                    Button("Распр.", { com.dimalab.storymodengine.client.editor.history.EditorAlign.distribute(axis) }, enabled = count >= 3, variant = UiButtonVariant.GHOST)
                }
            }
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f)) {
            Button("На землю", { com.dimalab.storymodengine.client.editor.history.EditorAlign.dropToGround() }, variant = UiButtonVariant.GHOST)
            Button("Префаб…", { com.dimalab.storymodengine.client.editor.prefab.Prefabs.saveDialogOpen = true }, variant = UiButtonVariant.GHOST)
            Button("Удалить", { com.dimalab.storymodengine.client.editor.viewport.EditorWorldOps.delete() }, variant = UiButtonVariant.DANGER)
        }
    }
}

private fun describe(entity: Entity): List<PropertyLine> {
    val lines = ArrayList<PropertyLine>()
    lines += PropertyLine("Тип", typeName(entity))
    lines += PropertyLine("ID", entity.id.toString())
    lines += PropertyLine("UUID", entity.uuid.toString())
    if (entity is NpcEntity) {
        lines += PropertyLine("Скрипт", entity.scriptName().ifEmpty { "—" })
        lines += PropertyLine("Модель", entity.modelName().ifEmpty { "—" })
        lines += PropertyLine("Поведение", entity.behavior().name)
    }
    if (entity is ModelEntity) {
        lines += PropertyLine("Модель", entity.modelName().ifEmpty { "—" })
    }
    if (entity is com.dimalab.storymodengine.common.actor.SmeActorEntity) {
        lines += PropertyLine("Актёр", entity.kind().title())
        lines += PropertyLine("Имя", entity.actorName())
    }
    lines += PropertyLine("Позиция", String.format(Locale.ROOT, "%.1f, %.1f, %.1f", entity.x, entity.y, entity.z))
    lines += PropertyLine("Поворот", String.format(Locale.ROOT, "%.0f°, %.0f°", entity.yRot, entity.xRot))
    if (entity is LivingEntity) {
        lines += PropertyLine("Здоровье", String.format(Locale.ROOT, "%.1f / %.1f", entity.health, entity.maxHealth))
    }
    return lines
}

private const val TIME_WIDTH = 46f
private const val LEVEL_WIDTH = 34f
private const val CHANNEL_WIDTH = 64f

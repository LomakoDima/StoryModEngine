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
            Text("${filtered.size} / ${records.size}", modifier = Modifier.textWrap(false).fontSize(7f).foreground(colors.textMuted))
        }
        LazyColumn(state = listState, modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).background(withAlpha(0xFF000000.toInt(), 0x40)).borderRadius(3f)) {
            items(filtered) { record -> ConsoleRow(record) }
        }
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

private data class ObjectRow(val id: Int, val name: String, val type: String, val distance: Float, val group: Int)

@Composable
fun ObjectsPanel() {
    val colors = LocalUiTheme.current.colors
    var rows by remember { mutableStateOf(emptyList<ObjectRow>()) }
    val expanded = remember { mutableStateMapOf(0 to true, 1 to true, 2 to true) }

    LaunchedEffect(Unit) {
        var last = 0L
        while (isActive) {
            val now = withFrameNanos { it }
            if (now - last < 1_000_000_000L && rows.isNotEmpty()) continue
            last = now
            rows = scanObjects()
        }
    }

    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(4f).gap(3f).scrollable()) {
        val titles = listOf("NPC", "Пропы", "Существа")
        for (group in 0..2) {
            val members = rows.filter { it.group == group }
            CollapsibleSection(
                title = "${titles[group]} (${members.size})",
                expanded = expanded[group] == true,
                onToggle = { expanded[group] = expanded[group] != true },
            ) {
                if (members.isEmpty()) {
                    Text("Ничего поблизости", modifier = Modifier.fontSize(8f).foreground(colors.textMuted))
                }
                for (row in members.take(MAX_ROWS)) {
                    val selected = EditorSelection.entityId == row.id
                    Row(
                        modifier = Modifier
                            .width(UiLength.Percent(100f))
                            .padding(3f, 2f)
                            .gap(4f)
                            .alignItems(UiAlign.SPACE_BETWEEN, UiAlign.CENTER)
                            .borderRadius(3f)
                            .background(if (selected) withAlpha(colors.accent, 0x60) else 0)
                            .cursor(UiCursorShape.POINTER)
                            .hovered { background(if (selected) withAlpha(colors.accent, 0x80) else colors.surfaceHover) }
                            .onClick { EditorSelection.entityId = row.id },
                    ) {
                        Column(modifier = Modifier.grow(1f).gap(1f)) {
                            Text(row.name, modifier = Modifier.textOverflow(UiTextOverflow.ELLIPSIS))
                            Text(row.type, modifier = Modifier.fontSize(7f).textOverflow(UiTextOverflow.ELLIPSIS).foreground(colors.textMuted))
                        }
                        Text(String.format(Locale.ROOT, "%.0f м", row.distance), modifier = Modifier.textWrap(false).foreground(colors.textMuted))
                    }
                }
            }
        }
    }
}

private fun scanObjects(): List<ObjectRow> {
    val minecraft = Minecraft.getInstance()
    val level = minecraft.level ?: return emptyList()
    val player = minecraft.player ?: return emptyList()
    val result = ArrayList<ObjectRow>()
    for (entity in level.entitiesForRendering()) {
        if (entity is Player) continue
        val distance = sqrt(entity.distanceToSqr(player)).toFloat()
        if (distance > SCAN_RADIUS) continue
        val group = when (entity) {
            is NpcEntity -> 0
            is ModelEntity -> 1
            is LivingEntity -> 2
            else -> continue
        }
        result += ObjectRow(entity.id, displayName(entity), typeName(entity), distance, group)
    }
    result.sortBy { it.distance }
    return result
}

private fun displayName(entity: Entity): String =
    if (entity is ModelEntity && !entity.hasCustomName() && entity.modelName().isNotEmpty()) "◆ ${entity.modelName()}" else entity.displayName.string

private fun typeName(entity: Entity): String = ForgeRegistries.ENTITY_TYPES.getKey(entity.type)?.toString() ?: entity.type.descriptionId

private data class PropertyLine(val label: String, val value: String)

@Composable
fun PropertiesPanel() {
    val colors = LocalUiTheme.current.colors
    var lines by remember { mutableStateOf<List<PropertyLine>?>(null) }
    var title by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        while (isActive) {
            withFrameNanos { }
            val id = EditorSelection.entityId
            val entity = id?.let { Minecraft.getInstance().level?.getEntity(it) }
            if (entity == null) {
                if (lines != null) lines = null
                continue
            }
            val next = describe(entity)
            if (next != lines) lines = next
            val name = displayName(entity)
            if (name != title) title = name
        }
    }

    val shown = lines
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(6f).gap(4f).scrollable()) {
        if (shown == null) {
            Box(modifier = Modifier.width(UiLength.Percent(100f)).padding(4f, 12f)) {
                Text(
                    "Выберите объект в панели «Объекты» или кликом во вьюпорте",
                    modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).foreground(colors.textMuted),
                )
            }
        } else {
            Text(title, modifier = Modifier.textOverflow(UiTextOverflow.ELLIPSIS).fontSize(11f))
            for (line in shown) {
                Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(6f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    Text(line.label, modifier = Modifier.width(UiLength.Px(62f)).textWrap(false).foreground(colors.textMuted))
                    Box(modifier = Modifier.grow(1f).padding(4f, 2f).borderRadius(3f).background(withAlpha(0xFF000000.toInt(), 0x40))) {
                        Text(line.value, modifier = Modifier.textOverflow(UiTextOverflow.ELLIPSIS))
                    }
                }
            }
            EditorSelection.entityId?.let { TransformEditor(it) }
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
private const val SCAN_RADIUS = 64f
private const val MAX_ROWS = 100

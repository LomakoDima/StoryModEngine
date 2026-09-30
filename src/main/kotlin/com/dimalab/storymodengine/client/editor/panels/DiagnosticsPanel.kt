package com.dimalab.storymodengine.client.editor.panels

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.editor.EditorLogBuffer
import com.dimalab.storymodengine.client.editor.EditorSelection
import com.dimalab.storymodengine.client.editor.dock.EditorLayout
import com.dimalab.storymodengine.client.editor.dock.EditorWindows
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.client.editor.ui.NoticeKind
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.CollapsibleSection
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiRadius
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.UiFrameStats
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.client.vfx.compile.VfxRegistry
import com.dimalab.storymodengine.client.vfx.debug.VfxStats
import com.dimalab.storymodengine.client.vfx.render.VfxAtlas
import kotlinx.coroutines.isActive
import net.minecraft.client.Minecraft
import java.util.Locale

private class DiagnosticLine(val label: String, val value: String, val warn: Boolean = false)

@Composable
fun DiagnosticsPanel() {
    val colors = LocalUiTheme.current.colors
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (isActive) {
            withFrameNanos { now ->
                if (now - last > 250_000_000L) {
                    last = now
                    tick++
                }
            }
        }
    }
    val sections = remember(tick) { collect() }
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(UiSpacing.XS).gap(UiSpacing.XS)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Icon("bug", 11f, colors.accent)
            Text("Диагностика", modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY_STRONG))
            Box(modifier = Modifier.grow(1f))
            Button("Скопировать отчёт", { copyReport(sections) }, variant = UiButtonVariant.GHOST)
            Button("Тест уведомлений", { testNotifications() }, variant = UiButtonVariant.GHOST)
            Button("Собрать мусор", { runGc() }, variant = UiButtonVariant.GHOST)
        }
        Column(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).gap(UiSpacing.XS).scrollable()) {
            for ((title, lines) in sections) {
                val open = expanded[title] ?: true
                CollapsibleSection(title, open, { expanded[title] = !open }, modifier = Modifier.width(UiLength.Percent(100f))) {
                    Column(
                        modifier = Modifier
                            .width(UiLength.Percent(100f))
                            .padding(UiSpacing.XS)
                            .gap(1f)
                            .borderRadius(UiRadius.SM)
                            .background(withAlpha(0xFF000000.toInt(), 0x30)),
                    ) {
                        for (line in lines) {
                            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.SM).alignItems(UiAlign.START, UiAlign.CENTER)) {
                                Text(
                                    line.label,
                                    modifier = Modifier.width(UiLength.Px(LABEL_WIDTH)).textStyle(UiTextRole.CAPTION)
                                        .foreground(colors.textMuted).textOverflow(UiTextOverflow.ELLIPSIS),
                                )
                                Text(
                                    line.value,
                                    modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS)
                                        .foreground(if (line.warn) 0xFFF0B84A.toInt() else colors.text),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun collect(): List<Pair<String, List<DiagnosticLine>>> {
    val minecraft = Minecraft.getInstance()
    val runtime = Runtime.getRuntime()
    val used = (runtime.totalMemory() - runtime.freeMemory()) / 1048576L
    val total = runtime.totalMemory() / 1048576L
    val max = runtime.maxMemory() / 1048576L
    val sample = UiFrameStats.latest
    val level = minecraft.level
    val player = minecraft.player
    val frame = ArrayList<DiagnosticLine>()
    val fps = minecraft.fpsString.substringBefore(" fps").trim().toIntOrNull() ?: 0
    frame += DiagnosticLine("FPS", minecraft.fpsString, fps in 1..29)
    if (sample != null) {
        frame += DiagnosticLine("UI всего", fmt(sample.totalMs) + " мс", sample.overBudget)
        frame += DiagnosticLine("Композиция", fmt(sample.composeMs) + " мс")
        frame += DiagnosticLine("Раскладка", fmt(sample.layoutMs) + " мс")
        frame += DiagnosticLine("Отрисовка", fmt(sample.renderMs) + " мс")
        frame += DiagnosticLine("Мир в UI", fmt(sample.worldMs) + " мс")
        frame += DiagnosticLine("Узлы", sample.nodes.toString())
        frame += DiagnosticLine("Замеры", "${sample.measureCalls} (кэш ${sample.measureHits})")
        frame += DiagnosticLine("Слои", sample.layers.toString())
        frame += DiagnosticLine("Батчи / вызовы", "${sample.batches} / ${sample.drawCalls}")
        frame += DiagnosticLine("Сущности в UI", sample.entities.toString())
    } else {
        frame += DiagnosticLine("Профайлер UI", "выключен")
    }

    val memory = listOf(
        DiagnosticLine("Занято", "$used МБ", used > max * 0.85),
        DiagnosticLine("Выделено", "$total МБ"),
        DiagnosticLine("Максимум", "$max МБ"),
        DiagnosticLine("Потоков", Thread.activeCount().toString()),
        DiagnosticLine("Java", System.getProperty("java.version") ?: "—"),
    )

    val world = ArrayList<DiagnosticLine>()
    if (level != null) {
        world += DiagnosticLine("Измерение", level.dimension().location().toString())
        world += DiagnosticLine("Сущности", level.entityCount.toString())
        world += DiagnosticLine("Время суток", (level.dayTime % 24000L).toString())
        world += DiagnosticLine("Погода", if (level.isThundering) "гроза" else if (level.isRaining) "дождь" else "ясно")
    } else {
        world += DiagnosticLine("Мир", "не загружен")
    }
    if (player != null) {
        world += DiagnosticLine("Игрок", String.format(Locale.ROOT, "%.1f, %.1f, %.1f", player.x, player.y, player.z))
        world += DiagnosticLine("Биом", level?.getBiome(player.blockPosition())?.unwrapKey()?.map { it.location().toString() }?.orElse("—") ?: "—")
    }

    val vfx = ArrayList<DiagnosticLine>()
    vfx += DiagnosticLine("Эффектов в реестре", VfxRegistry.count().toString())
    vfx += DiagnosticLine("Ошибок компиляции", VfxRegistry.errors().size.toString(), VfxRegistry.errors().isNotEmpty())
    vfx += DiagnosticLine("Страниц атласа", VfxAtlas.pages.size.toString())
    vfx += DiagnosticLine("Поколение атласа", VfxAtlas.generation.toString())
    vfx += DiagnosticLine("Симуляция", fmt(VfxStats.simMillis.toFloat()) + " мс")
    vfx += DiagnosticLine("Отрисовка", fmt(VfxStats.renderMillis.toFloat()) + " мс")
    vfx += DiagnosticLine("Вызовов / вершин", "${VfxStats.drawCalls} / ${VfxStats.vertices}")
    vfx += DiagnosticLine("Пик частиц", VfxStats.peakParticles.toString())
    val shaderPack = com.dimalab.storymodengine.client.model.IrisCompat.isShaderPackActive()
    vfx += DiagnosticLine(
        "Свечение (bloom)",
        when {
            !com.dimalab.storymodengine.client.vfx.render.VfxBloom.enabled -> "выключено в настройках"
            shaderPack -> "отдано шейдерпаку"
            !com.dimalab.storymodengine.client.vfx.render.VfxBlurShader.isAvailable() -> "шейдер не загрузился"
            else -> "свой проход, сила ${fmt(com.dimalab.storymodengine.client.vfx.render.VfxBloom.intensity)}"
        },
    )
    vfx += DiagnosticLine(
        "Мягкие края",
        when {
            !com.dimalab.storymodengine.client.vfx.render.VfxSceneDepth.allowed -> "выключены командой"
            !com.dimalab.storymodengine.client.vfx.render.VfxSceneDepth.supported -> "недоступна копия глубины"
            !com.dimalab.storymodengine.client.vfx.render.VfxParticleShader.isAvailable() -> "шейдер не загрузился"
            shaderPack -> "приближённые: Iris блокирует чужие шейдеры"
            else -> "включены"
        },
    )
    vfx += DiagnosticLine("Отсечено", "по дистанции ${VfxStats.distanceCulled}, по фрустуму ${VfxStats.frustumCulled}")
    for (line in VfxStats.lines()) vfx += DiagnosticLine("", line)

    val editor = listOf(
        DiagnosticLine("Панелей открыто", EditorLayout.groups().sumOf { it.tabs.size }.toString()),
        DiagnosticLine("Групп доков", EditorLayout.groups().size.toString()),
        DiagnosticLine("Плавающих окон", EditorWindows.windows.size.toString()),
        DiagnosticLine("Раскладка", if (EditorLayout.locked) "заблокирована" else "свободна"),
        DiagnosticLine("Выделено объектов", EditorSelection.count.toString()),
        DiagnosticLine("Проблем в логе", EditorLogBuffer.unseenProblems.toString(), EditorLogBuffer.unseenProblems > 0),
        DiagnosticLine("Уведомлений", EditorNotifications.items.size.toString()),
    )

    return listOf(
        "Кадр" to frame,
        "Память" to memory,
        "Мир" to world,
        "VFX" to vfx,
        "Редактор" to editor,
    )
}

private fun copyReport(sections: List<Pair<String, List<DiagnosticLine>>>) {
    val text = buildString {
        append("StoryModEngine — диагностика\n")
        for ((title, lines) in sections) {
            append("\n[").append(title).append("]\n")
            for (line in lines) {
                if (line.label.isEmpty()) append("  ").append(line.value).append('\n')
                else append("  ").append(line.label).append(": ").append(line.value).append('\n')
            }
        }
    }
    Minecraft.getInstance().keyboardHandler.clipboard = text
    EditorNotifications.success("Отчёт скопирован", "Диагностика в буфере обмена")
}

private fun testNotifications() {
    EditorNotifications.info("Обычное уведомление", "Так выглядит info · закроется через 4 с")
    EditorNotifications.success("Готово", "Успешная операция")
    EditorNotifications.warning("Предупреждение", "Что-то стоит проверить")
    EditorNotifications.action(NoticeKind.ERROR, "Ошибка", "С кнопкой действия", "Открыть консоль") {
        com.dimalab.storymodengine.client.editor.assets.EditorDrawer.toggle("console")
    }
}

private fun runGc() {
    val runtime = Runtime.getRuntime()
    val before = (runtime.totalMemory() - runtime.freeMemory()) / 1048576L
    System.gc()
    val after = (runtime.totalMemory() - runtime.freeMemory()) / 1048576L
    EditorNotifications.info("Сборка мусора", "было $before МБ, стало $after МБ")
}

private fun fmt(value: Float): String = String.format(Locale.ROOT, "%.2f", value)

private const val LABEL_WIDTH = 110f

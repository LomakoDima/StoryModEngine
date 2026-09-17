package com.dimalab.storymodengine.client.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.api.ui.annotation.UiScreen
import com.dimalab.storymodengine.client.ui.Accordion
import com.dimalab.storymodengine.client.ui.BarChart
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Breadcrumbs
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.ChartSeries
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.CollapsibleSection
import com.dimalab.storymodengine.client.ui.ColorField
import com.dimalab.storymodengine.client.ui.ColorPicker
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.ComicPage
import com.dimalab.storymodengine.client.ui.ComicPanel
import com.dimalab.storymodengine.client.ui.DataTable
import com.dimalab.storymodengine.client.ui.Item
import com.dimalab.storymodengine.client.ui.KeyHint
import com.dimalab.storymodengine.client.ui.LineChart
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.RadialItem
import com.dimalab.storymodengine.client.ui.RadialMenu
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.SegmentedControl
import com.dimalab.storymodengine.client.ui.Slideshow
import com.dimalab.storymodengine.client.ui.Sparkline
import com.dimalab.storymodengine.client.ui.StatBar
import com.dimalab.storymodengine.client.ui.TableColumn
import com.dimalab.storymodengine.client.ui.Tabs
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TreeView
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiScreenDefinition
import com.dimalab.storymodengine.client.ui.UiSlideTransition
import com.dimalab.storymodengine.client.ui.UiStatBarVariant
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.clip
import com.dimalab.storymodengine.client.ui.fontFamily
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.particles.ParticleLayer
import com.dimalab.storymodengine.client.ui.particles.UiParticleConfig
import com.dimalab.storymodengine.client.ui.particles.UiParticlePresets
import com.dimalab.storymodengine.client.ui.particles.rememberParticleEmitter
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.time.Countdown
import com.dimalab.storymodengine.client.ui.time.GameClock
import com.dimalab.storymodengine.client.ui.time.LocalStopwatch
import com.dimalab.storymodengine.client.ui.time.UiGameClock
import com.dimalab.storymodengine.client.ui.time.UiTimeFormat
import com.dimalab.storymodengine.client.ui.time.rememberStopwatchState
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import kotlinx.coroutines.isActive
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraftforge.registries.ForgeRegistries
import java.util.Locale

@UiScreen("widgets2_test")
fun defineWidgetsTest2(): UiScreenDefinition = UiScreenDefinition(
    id = "widgets2_test",
    closeOnEscape = true,
    content = {
        val colors = LocalUiTheme.current.colors
        var tab by remember { mutableStateOf(0) }
        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            Column(
                modifier = Modifier
                    .align(UiAlign.CENTER, UiAlign.CENTER)
                    .size(UiLength.Px(440f), UiLength.Px(290f))
                    .padding(10f)
                    .gap(8f)
                    .background(0xF01B2028.toInt())
                    .border(1f, 0xFF5A6474.toInt(), radius = 8f)
                    .foreground(colors.text),
            ) {
                Tabs(listOf("Цвет", "Частицы", "Время", "Текст", "Сюжет", "Инструменты"), tab, { tab = it })
                Column(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).scrollable().gap(6f)) {
                    when (tab) {
                        0 -> ColorTab()
                        1 -> ParticlesTab()
                        2 -> TimeTab { action -> sendEvent { putString("action", action) } }
                        3 -> TextTab()
                        4 -> StoryTab()
                        else -> ToolsTab()
                    }
                }
            }
        }
    },
)

@Composable
private fun Caption(text: String) {
    Text(text, modifier = Modifier.fontSize(8f).foreground(LocalUiTheme.current.colors.textMuted))
}

@Composable
private fun ColorTab() {
    var color by remember { mutableStateOf(0xFF5B9BF0.toInt()) }
    var second by remember { mutableStateOf(0xFFFF7755.toInt()) }
    Row(modifier = Modifier.gap(10f)) {
        ColorPicker(color, { color = it })
        Column(modifier = Modifier.width(UiLength.Px(200f)).gap(6f)) {
            Box(modifier = Modifier.size(UiLength.Px(120f), UiLength.Px(60f)).background(color).borderRadius(6f))
            Text(String.format(Locale.ROOT, "#%08X", color))
            Caption("Пипетка берёт цвет с экрана, включая мир за интерфейсом.")
            Row(modifier = Modifier.gap(6f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Text("Поле цвета:")
                ColorField(second, { second = it })
            }
            Box(modifier = Modifier.size(UiLength.Px(120f), UiLength.Px(16f)).background(second).borderRadius(4f))
        }
    }
}

@Composable
private fun ParticlesTab() {
    val sparkles = rememberParticleEmitter(UiParticlePresets.sparkles)
    val confetti = rememberParticleEmitter(UiParticlePresets.confetti)
    val reward = rememberParticleEmitter(UiParticlePresets.rewardBurst)
    val embers = rememberParticleEmitter(UiParticlePresets.embers)
    val dust = rememberParticleEmitter(UiParticlePresets.dust)
    val stars = rememberParticleEmitter(UiParticleConfig(
        shape = com.dimalab.storymodengine.client.ui.particles.UiParticleShape.Texture("minecraft:textures/item/nether_star.png"),
        speedMin = 30f, speedMax = 80f, drag = 2f, sizeStart = 10f, sizeEnd = 2f, spinMin = -180f, spinMax = 180f,
        lifetimeMin = 0.8f, lifetimeMax = 1.4f,
    ))
    var emberOn by remember { mutableStateOf(false) }
    var dustOn by remember { mutableStateOf(false) }
    var live by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (isActive) {
            withFrameNanos { }
            val total = sparkles.liveCount + confetti.liveCount + reward.liveCount + embers.liveCount + dust.liveCount + stars.liveCount
            if (total != live) live = total
        }
    }
    embers.emitting = emberOn
    dust.emitting = dustOn
    embers.emitY = 150f
    Row(modifier = Modifier.gap(6f)) {
        Button("Искры", { sparkles.burstCentered(40) })
        Button("Конфетти", { confetti.burst(80, 200f, 150f) })
        Button("Награда", { reward.burstCentered(60) }, variant = UiButtonVariant.PRIMARY)
        Button("Звёзды", { stars.burstCentered(20) })
    }
    Row(modifier = Modifier.gap(10f)) {
        Checkbox(emberOn, { emberOn = it }, label = "Угли")
        Checkbox(dustOn, { dustOn = it }, label = "Пыль")
        Text("Живых частиц: $live")
    }
    Box(modifier = Modifier.size(UiLength.Px(400f), UiLength.Px(170f)).background(0xFF10131A.toInt()).borderRadius(6f).clip()) {
        Item(ItemStack(Items.DIAMOND), modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).size(UiLength.Px(32f), UiLength.Px(32f)))
        ParticleLayer(dust)
        ParticleLayer(embers)
        ParticleLayer(sparkles)
        ParticleLayer(reward)
        ParticleLayer(stars)
        ParticleLayer(confetti)
    }
}

@Composable
private fun TimeTab(send: (String) -> Unit) {
    val end = remember { UiGameClock.nowTicks().toLong() + 30L * 20L }
    val stopwatch = rememberStopwatchState()
    Row(modifier = Modifier.gap(8f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Text("Обратный отсчёт (30 с):")
        Countdown(end, modifier = Modifier.fontStyle(bold = true))
        Countdown(end, format = UiTimeFormat.COMPACT)
    }
    Row(modifier = Modifier.gap(8f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Text("Секундомер:")
        LocalStopwatch(stopwatch, modifier = Modifier.fontStyle(bold = true))
        Button(if (stopwatch.running) "Пауза" else "Старт", { stopwatch.toggle() })
        Button("Круг", { stopwatch.lap() }, enabled = stopwatch.running)
        Button("Сброс", { stopwatch.reset() })
    }
    for ((index, lap) in stopwatch.laps.withIndex()) {
        Caption("Круг ${stopwatch.laps.size - index}: ${UiTimeFormat.SECONDS_TENTHS.format(lap)} с")
    }
    Row(modifier = Modifier.gap(8f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Text("Игровое время:")
        GameClock()
    }
    Caption("Таймеры в HUD идут с сервера и остаются после закрытия экрана и перезахода.")
    Row(modifier = Modifier.gap(6f)) {
        Button("HUD: отсчёт 20 с", { send("hud_countdown") }, variant = UiButtonVariant.PRIMARY)
        Button("HUD: секундомер", { send("hud_stopwatch") })
        Button("HUD: убрать всё", { send("hud_clear") }, variant = UiButtonVariant.DANGER)
    }
}

@Composable
private fun TextTab() {
    val longName = "Зачарованный незеритовый меч древнего стража северных руин"
    var crumbs by remember { mutableStateOf(listOf("Журнал", "Глава 2", "Северные руины", "Страж", "Разговор", "Ключ", "Дверь")) }
    Caption("Обрезка многоточием, бегущая строка всегда и при наведении (ширина 150):")
    for ((label, mode) in listOf("CLIP" to UiTextOverflow.CLIP, "ELLIPSIS" to UiTextOverflow.ELLIPSIS, "MARQUEE" to UiTextOverflow.MARQUEE, "ON_HOVER" to UiTextOverflow.MARQUEE_ON_HOVER)) {
        Row(modifier = Modifier.gap(6f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Text(label, modifier = Modifier.width(UiLength.Px(60f)).foreground(LocalUiTheme.current.colors.textMuted))
            Box(modifier = Modifier.size(UiLength.Px(154f), UiLength.Px(13f)).padding(2f).background(withAlpha(0xFF000000.toInt(), 0x50)).borderRadius(2f)) {
                Text(longName, modifier = Modifier.width(UiLength.Px(150f)).textOverflow(mode))
            }
        }
    }
    Caption("Шрифт Noto Sans:")
    Box(modifier = Modifier.size(UiLength.Px(154f), UiLength.Px(13f)).padding(2f).background(withAlpha(0xFF000000.toInt(), 0x50)).borderRadius(2f)) {
        Text(longName, modifier = Modifier.width(UiLength.Px(150f)).textOverflow(UiTextOverflow.ELLIPSIS).fontFamily("storymodengine:noto_sans"))
    }
    Caption("Хлебные крошки (7 уровней, середина сворачивается в меню):")
    Breadcrumbs(crumbs, onSelect = { crumbs = crumbs.take(it + 1) })
    Button("Сбросить путь", { crumbs = listOf("Журнал", "Глава 2", "Северные руины", "Страж", "Разговор", "Ключ", "Дверь") })
}

@Composable
private fun StoryTab() {
    val colors = LocalUiTheme.current.colors
    var picked by remember { mutableStateOf("—") }
    var hp by remember { mutableStateOf(80f) }
    var stamina by remember { mutableStateOf(60f) }
    var boss by remember { mutableStateOf(500f) }
    var slide by remember { mutableStateOf(0) }
    var transition by remember { mutableStateOf(0) }
    var revealed by remember { mutableStateOf(1) }
    val radialItems = remember {
        listOf(
            RadialItem("Помахать", ItemStack(Items.FEATHER), hint = "эмоция"),
            RadialItem("Еда", ItemStack(Items.BREAD), children = listOf(
                RadialItem("Хлеб", ItemStack(Items.BREAD)),
                RadialItem("Яблоко", ItemStack(Items.APPLE)),
                RadialItem("Стейк", ItemStack(Items.COOKED_BEEF)),
            )),
            RadialItem("Меч", ItemStack(Items.IRON_SWORD), hint = "достать"),
            RadialItem("Щит", ItemStack(Items.SHIELD)),
            RadialItem("Факел", ItemStack(Items.TORCH)),
            RadialItem("Недоступно", ItemStack(Items.BARRIER), enabled = false),
        )
    }
    Row(modifier = Modifier.gap(10f)) {
        Column(modifier = Modifier.gap(4f)) {
            RadialMenu(radialItems, onSelect = { path -> picked = path.joinToString(" › ") }, onDismiss = { picked = "закрыто" })
            Caption("Выбор: $picked")
        }
        Column(modifier = Modifier.gap(5f)) {
            Row(modifier = Modifier.gap(10f)) {
                KeyHint("key.inventory", "Инвентарь")
                KeyHint("key.drop", "Выбросить")
            }
            Row(modifier = Modifier.gap(10f)) {
                KeyHint("key.attack", "Атака")
                KeyHint("key.sneak", "Красться")
            }
            StatBar(hp, 100f, 0xFFE0443C.toInt(), label = "Здоровье", segments = 10)
            StatBar(stamina, 100f, 0xFF4CC46A.toInt(), variant = UiStatBarVariant.COMPACT)
            Row(modifier = Modifier.gap(4f)) {
                Button("−15", { hp = (hp - 15f).coerceAtLeast(0f); stamina = (stamina - 20f).coerceAtLeast(0f) }, variant = UiButtonVariant.DANGER)
                Button("+10", { hp = (hp + 10f).coerceAtMost(100f); stamina = (stamina + 15f).coerceAtMost(100f) })
            }
            StatBar(boss, 500f, 0xFF9B4DFF.toInt(), variant = UiStatBarVariant.BOSS, label = "Древний страж", length = 130f)
            Button("Удар по боссу", { boss = (boss - 60f).coerceAtLeast(0f).let { if (it == 0f) 500f else it } })
        }
    }
    Caption("Слайдшоу:")
    SegmentedControl(listOf("Fade", "Slide", "Zoom"), transition, { transition = it })
    Slideshow(
        count = 4,
        index = slide,
        onIndexChange = { slide = it },
        width = 300f,
        height = 90f,
        transition = UiSlideTransition.values()[transition],
        autoAdvanceMillis = 3500L,
    ) { page ->
        val tints = listOf(0xFF3B5B8C.toInt(), 0xFF8C3B5B.toInt(), 0xFF3B8C5E.toInt(), 0xFF8C7A3B.toInt())
        val icons = listOf(Items.COMPASS, Items.MAP, Items.WRITABLE_BOOK, Items.ENDER_EYE)
        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).background(tints[page])) {
            Row(modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).gap(8f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Item(ItemStack(icons[page]), modifier = Modifier.size(UiLength.Px(32f), UiLength.Px(32f)))
                Text("Кадр ${page + 1}", modifier = Modifier.fontSize(18f).fontStyle(bold = true))
            }
        }
    }
    Caption("Комикс (щелчок или Space — следующая панель):")
    val panels = remember {
        listOf(
            ComicPanel(0f, 0f, 0.5f, 0.5f), ComicPanel(0.5f, 0f, 0.5f, 0.5f),
            ComicPanel(0f, 0.5f, 0.33f, 0.5f), ComicPanel(0.33f, 0.5f, 0.34f, 0.5f), ComicPanel(0.67f, 0.5f, 0.33f, 0.5f),
        )
    }
    ComicPage(panels, revealed, onReveal = { revealed = it }, width = 300f, height = 140f, onFinished = { revealed = 1 }) { i ->
        val lines = listOf("Ночь. Руины.", "Кто-то идёт…", "Страж!", "Меч блеснул", "Бой начался")
        val items = listOf(Items.CLOCK, Items.LANTERN, Items.IRON_HELMET, Items.IRON_SWORD, Items.FIRE_CHARGE)
        Column(modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).gap(3f).alignItems(UiAlign.CENTER, UiAlign.START)) {
            Item(ItemStack(items[i]), modifier = Modifier.size(UiLength.Px(24f), UiLength.Px(24f)))
            Text(lines[i], modifier = Modifier.textWrap(false).foreground(colors.text))
        }
    }
}

private data class TableRow(val id: Int, val name: String, val count: Int, val weight: Float, val namespace: String)

@Composable
private fun ToolsTab() {
    val colors = LocalUiTheme.current.colors
    var section by remember { mutableStateOf(0) }
    SegmentedControl(listOf("Дерево", "Таблица", "Секции", "Графики"), section, { section = it }, segmentWidth = 70f)
    when (section) {
        0 -> {
            val tree = remember { buildItemTree() }
            var selected by remember { mutableStateOf<Any?>(null) }
            Caption("Реестр предметов: пространство имён › первая буква › предмет (${tree.second} узлов)")
            TreeView(
                roots = tree.first,
                children = { it.children },
                key = { it.key },
                selectedKey = selected,
                onSelect = { selected = it.key },
                modifier = Modifier.size(UiLength.Px(410f), UiLength.Px(170f)),
            ) { node, _ ->
                Row(modifier = Modifier.gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    if (node.item != null) {
                        Item(ItemStack(node.item), tooltip = false, decorations = false, modifier = Modifier.size(UiLength.Px(9f), UiLength.Px(9f)))
                    }
                    Text(node.label, modifier = Modifier.textWrap(false))
                    if (node.children != null) Text("(${node.children.size})", modifier = Modifier.textWrap(false).foreground(colors.textMuted))
                }
            }
        }
        1 -> {
            val rows = remember {
                val random = java.util.Random(7)
                val all = ForgeRegistries.ITEMS.keys.toList()
                List(500) { i ->
                    val id = all[random.nextInt(all.size)]
                    TableRow(i + 1, id.path, random.nextInt(64) + 1, random.nextFloat() * 50f, id.namespace)
                }
            }
            var selected by remember { mutableStateOf<Any?>(null) }
            val columns = remember {
                listOf(
                    TableColumn<TableRow>("#", 34f, sort = compareBy { it.id }, align = UiAlign.END) { Text(it.id.toString(), modifier = Modifier.textWrap(false)) },
                    TableColumn("Предмет", 150f, sort = compareBy { it.name }) { Text(it.name, modifier = Modifier.textOverflow(UiTextOverflow.ELLIPSIS)) },
                    TableColumn("Кол-во", 50f, sort = compareBy { it.count }, align = UiAlign.END) { Text(it.count.toString(), modifier = Modifier.textWrap(false)) },
                    TableColumn("Вес", 60f, sort = compareBy { it.weight }, align = UiAlign.END) { Text(String.format(Locale.ROOT, "%.2f", it.weight), modifier = Modifier.textWrap(false)) },
                    TableColumn("Мод", 90f, sort = compareBy { it.namespace }) { Text(it.namespace, modifier = Modifier.textWrap(false)) },
                )
            }
            Caption("500 строк: щелчок по заголовку сортирует, край заголовка тянет ширину.")
            DataTable(rows, columns, key = { it.id }, selectedKey = selected, onRowClick = { selected = it.id }, modifier = Modifier.size(UiLength.Px(410f), UiLength.Px(170f)))
        }
        2 -> {
            var extra by remember { mutableStateOf(false) }
            Accordion(
                listOf(
                    "Задание" to { Text("Найти ключ от северной двери и вернуться к стражу до рассвета.", modifier = Modifier.width(UiLength.Px(380f))) },
                    "Награда" to {
                        Row(modifier = Modifier.gap(4f)) {
                            Item(ItemStack(Items.EMERALD, 12))
                            Item(ItemStack(Items.IRON_SWORD))
                        }
                    },
                    "Заметки" to {
                        Column(modifier = Modifier.gap(3f)) {
                            Text("Секция меняет высоту плавно, даже когда содержимое растёт.")
                            Checkbox(extra, { extra = it }, label = "Показать ещё строки")
                            if (extra) {
                                repeat(4) { Text("Дополнительная строка ${it + 1}") }
                            }
                        }
                    },
                ),
                modifier = Modifier.width(UiLength.Px(400f)),
            )
            var open by remember { mutableStateOf(true) }
            CollapsibleSection("Отдельная секция", open, { open = !open }, modifier = Modifier.width(UiLength.Px(400f))) {
                Text("Независимая сворачиваемая секция.")
            }
        }
        else -> {
            val frameTimes = remember { mutableStateListOf<Float>() }
            val fps = remember { mutableStateListOf<Float>() }
            LaunchedEffect(Unit) {
                var last = withFrameNanos { it }
                var skip = 0
                while (isActive) {
                    val now = withFrameNanos { it }
                    val ms = (now - last) / 1_000_000f
                    last = now
                    if (++skip % 3 != 0) continue
                    frameTimes.add(ms)
                    fps.add(if (ms > 0f) (1000f / ms).coerceAtMost(300f) else 0f)
                    while (frameTimes.size > 120) frameTimes.removeAt(0)
                    while (fps.size > 120) fps.removeAt(0)
                }
            }
            LineChart(
                listOf(
                    ChartSeries("мс/кадр", frameTimes.toList(), 0xFF5B9BF0.toInt(), fillArea = true),
                ),
                width = 410f, height = 80f, yMin = 0f,
            )
            Row(modifier = Modifier.gap(10f)) {
                BarChart(
                    listOf("Пн" to 12f, "Вт" to 19f, "Ср" to 7f, "Чт" to 23f, "Пт" to 15f, "Сб" to 30f, "Вс" to 9f),
                    width = 200f, height = 80f,
                )
                Column(modifier = Modifier.gap(4f)) {
                    Row(modifier = Modifier.gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                        Text("FPS", modifier = Modifier.width(UiLength.Px(30f)))
                        Sparkline(fps.toList(), width = 120f)
                    }
                    Row(modifier = Modifier.gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                        Text("мс", modifier = Modifier.width(UiLength.Px(30f)))
                        Sparkline(frameTimes.toList(), width = 120f, color = 0xFFFFAA55.toInt())
                    }
                }
            }
        }
    }
}

private class ItemTreeNode(val key: String, val label: String, val item: Item?, val children: List<ItemTreeNode>?)

private fun buildItemTree(): Pair<List<ItemTreeNode>, Int> {
    var count = 0
    val byNamespace = ForgeRegistries.ITEMS.entries.groupBy { it.key.location().namespace }
    val roots = byNamespace.keys.sorted().map { namespace ->
        val byLetter = byNamespace.getValue(namespace).groupBy { it.key.location().path.first().uppercaseChar() }
        val letters = byLetter.keys.sorted().map { letter ->
            val leaves = byLetter.getValue(letter).sortedBy { it.key.location().path }.map { entry ->
                count++
                val location: ResourceLocation = entry.key.location()
                ItemTreeNode(location.toString(), location.path, entry.value, null)
            }
            count++
            ItemTreeNode("$namespace/$letter", letter.toString(), null, leaves)
        }
        count++
        ItemTreeNode(namespace, namespace, null, letters)
    }
    return roots to count
}

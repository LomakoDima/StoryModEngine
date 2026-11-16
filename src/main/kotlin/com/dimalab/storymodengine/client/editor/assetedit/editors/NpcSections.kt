package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.CommitTextField
import com.dimalab.storymodengine.client.editor.assetedit.DetailsSection
import com.dimalab.storymodengine.client.editor.assetedit.NumberInput
import com.dimalab.storymodengine.client.editor.assetedit.ToolbarButton
import com.dimalab.storymodengine.client.editor.assetedit.docs.NpcBehaviorKind
import com.dimalab.storymodengine.client.editor.assetedit.docs.NpcDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.NpcInstanceDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.NpcParam
import com.dimalab.storymodengine.client.editor.assetedit.docs.NpcProperties
import com.dimalab.storymodengine.client.editor.assetedit.docs.NpcSection
import com.dimalab.storymodengine.client.editor.assetedit.docs.NpcTemplateDocument
import com.dimalab.storymodengine.client.editor.assetedit.recipe.ItemDrag
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.CollapsibleSection
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.FlowRow
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.Item
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Switch
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.centerItems
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.dragOver
import com.dimalab.storymodengine.client.ui.dropTarget
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplate
import com.dimalab.storymodengine.common.scripting.SmeEdit
import com.dimalab.storymodengine.common.scripting.api.SmeApi
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.registries.ForgeRegistries
import java.util.Locale
import kotlin.math.roundToInt

const val NPC_WARNING = 0xFFF0B84A.toInt()
private const val SLOT = 24f
private const val COLUMNS = 9

class NpcEvent(val key: String, val keyword: String, val title: String, val description: String, val context: String)

val NPC_EVENTS = listOf(
    NpcEvent("interact", "on interact", "Игрок нажал ПКМ", "Основное действие: разговор, торговля, выдача квеста", "self, player"),
    NpcEvent("shift_interact", "on shift_interact", "Игрок нажал Shift + ПКМ", "Второе действие, например осмотр или настройки спутника", "self, player"),
    NpcEvent("hit", "on hit", "Игрок ударил NPC", "Ответ на удар: реплика, атака в ответ, штраф к репутации", "self, player, attacker"),
    NpcEvent("death", "on death", "NPC погиб", "Последствия гибели: провал квеста, награда, сообщение", "self, player, attacker"),
    NpcEvent("near", "on near 6", "Игрок подошёл близко", "Срабатывает один раз при каждом входе игрока в радиус", "self, player"),
)

class NpcProblem(val section: NpcSection, val text: String)

fun npcHandlers(document: NpcDocument): List<SmeEdit.Handler> {
    val id = document.templateId ?: return emptyList()
    val source = when (document) {
        is NpcTemplateDocument -> document.logicSource()
        is NpcInstanceDocument -> document.logicSource()
        else -> null
    } ?: return emptyList()
    return try {
        SmeEdit.npcHandlers(source, id.toString())
    } catch (e: RuntimeException) {
        emptyList()
    }
}

fun npcProblems(document: NpcDocument, handlers: List<SmeEdit.Handler>): List<NpcProblem> {
    val out = ArrayList<NpcProblem>()
    val template = document.effective
    if (document is NpcInstanceDocument && document.templateId == null) {
        out += NpcProblem(NpcSection.OVERVIEW, "Не выбран шаблон — выберите его выше или создайте из этого NPC")
    }
    val model = template.appearance().model()
    if (!NpcProperties.modelKnown(model)) {
        out += NpcProblem(NpcSection.APPEARANCE, "Модель «$model» не найдена — NPC будет невидим")
    }
    val patrol = template.behavior().patrol()
    if (patrol.enabled() && patrol.points().size < 2) {
        out += NpcProblem(NpcSection.BEHAVIOR, "Патруль включён, но в маршруте меньше двух точек")
    }
    if (template.behavior().mode() == "stationary" && (template.behavior().wander().enabled() || patrol.enabled())) {
        out += NpcProblem(NpcSection.BEHAVIOR, "Характер «Стоит на месте» отменяет прогулку и патруль")
    }
    for ((key, title) in listOf("onInteract" to "ПКМ", "onShiftInteract" to "Shift + ПКМ")) {
        val action = if (key == "onInteract") template.interaction().onInteract() else template.interaction().onShiftInteract()
        val type = action.type()
        if (type == "dialogue" || type == "shop" || type == "trade" || type == "flow") {
            val what = NpcProperties.ACTION_TITLES[type]?.lowercase(Locale.ROOT) ?: type
            if (action.target().isBlank()) {
                out += NpcProblem(NpcSection.INTERACTIONS, "$title: выбрано «$what», но не указано, что именно")
            } else if (!NpcProperties.targetKnown(type, action.target())) {
                out += NpcProblem(NpcSection.INTERACTIONS, "$title: «${action.target()}» не найдено")
            }
        }
        if (type == "inventory" && template.inventory().size() <= 0) {
            out += NpcProblem(NpcSection.INVENTORY, "$title открывает инвентарь NPC, но слотов у него 0")
        }
    }
    if (template.inventory().items().count { !it.isEmpty } > template.inventory().size()) {
        out += NpcProblem(NpcSection.INVENTORY, "Стартовых предметов больше, чем слотов")
    }
    return out
}

@Composable
fun NpcSectionDetails(document: NpcDocument, host: NpcLogicHost) {
    document.revision
    when (document.section) {
        NpcSection.OVERVIEW -> OverviewSection(document, host)
        NpcSection.APPEARANCE -> Unit
        NpcSection.STATS -> AttributesSection(document)
        NpcSection.BEHAVIOR -> BehaviorSection(document)
        NpcSection.INTERACTIONS -> InteractionsSection(document, host)
        NpcSection.INVENTORY -> InventorySection(document)
        NpcSection.LOGIC -> LogicSection(document, host)
    }
}

interface NpcLogicHost {
    fun version(): Int
    fun addHandler(event: NpcEvent)
    fun openHandler(event: NpcEvent)
    fun openLogic()
}

@Composable
private fun NpcCard(accent: Boolean = false, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val colors = LocalUiTheme.current.colors
    var modifier = Modifier
        .width(UiLength.Percent(100f))
        .padding(6f, 5f)
        .gap(3f)
        .borderRadius(3f)
        .background(if (accent) withAlpha(colors.accent, 0x28) else colors.surfaceRaised)
        .border(1f, if (accent) colors.accent else withAlpha(colors.border, 0x60), 3f)
    if (onClick != null) {
        modifier = modifier.cursor(UiCursorShape.POINTER).hovered { background(withAlpha(colors.accent, 0x38)) }.onClick { onClick() }
    }
    Column(modifier = modifier) { content() }
}

@Composable
private fun Caption(text: String, color: Int? = null) {
    val colors = LocalUiTheme.current.colors
    Text(text, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, color ?: colors.textMuted))
}

@Composable
private fun OverrideReset(document: NpcDocument, path: String) {
    if (document !is NpcInstanceDocument || !document.isOverridden(path)) return
    val colors = LocalUiTheme.current.colors
    Text("изменено", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, colors.accent))
    ToolbarButton("undo", null, "Вернуть значение шаблона") { document.reset(path) }
}

@Composable
private fun LabeledRow(label: String, hint: String? = null, content: @Composable () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Column(modifier = Modifier.width(UiLength.Px(112f))) {
            Text(label, modifier = Modifier.textStyle(UiTextRole.BODY).foreground(colors.textMuted))
            if (hint != null) Text(hint, modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textDisabled))
        }
        Box(modifier = Modifier.grow(1f)) { content() }
    }
}

@Composable
private fun ParamRow(document: NpcDocument, param: NpcParam) {
    LabeledRow(param.label, param.hint) {
        NumberInput(document.number(param.path), param.decimals, document.editable, min = param.min, max = param.max) { next ->
            document.set(param.path, next.coerceIn(param.min, param.max))
        }
    }
}

@Composable
private fun OverviewSection(document: NpcDocument, host: NpcLogicHost) {
    val colors = LocalUiTheme.current.colors
    host.version()
    val handlers = remember(document.revision, host.version()) { npcHandlers(document) }
    val problems = remember(document.revision, host.version()) { npcProblems(document, handlers) }
    val template = document.effective

    if (problems.isNotEmpty()) {
        DetailsSection("Требует внимания") {
            for (problem in problems) {
                Row(
                    modifier = Modifier
                        .width(UiLength.Percent(100f))
                        .padding(4f, 3f)
                        .gap(5f)
                        .alignItems(UiAlign.START, UiAlign.CENTER)
                        .borderRadius(3f)
                        .background(withAlpha(NPC_WARNING, 0x22))
                        .cursor(UiCursorShape.POINTER)
                        .hovered { background(withAlpha(NPC_WARNING, 0x40)) }
                        .onClick { document.open(problem.section) },
                ) {
                    Icon("warning", 10f, NPC_WARNING)
                    Text(problem.text, modifier = Modifier.grow(1f).textStyle(UiTextRole.CAPTION))
                    Icon("chevron_right", 8f, colors.textMuted)
                }
            }
        }
    }

    DetailsSection("Что настроено") {
        val a = template.appearance()
        SummaryRow(document, NpcSection.APPEARANCE, "модель ${a.model().ifBlank { "player_model" }}" +
            (if (a.skin().isNotBlank()) " · скин ${a.skin()}" else "") + (if (a.scale() != 1f) " · масштаб ${shortNumber(a.scale().toDouble())}" else ""))
        val s = template.stats()
        SummaryRow(document, NpcSection.STATS, "здоровье ${shortNumber(s.health().toDouble())}" +
            (if (s.invulnerable()) " · неуязвимый" else "") + (if (s.attributes().isNotEmpty()) " · атрибутов: ${s.attributes().size}" else ""))
        val enabled = NpcProperties.BEHAVIORS.filter { document.bool(it.enabledPath) }.map { it.title.lowercase(Locale.ROOT) }
        SummaryRow(document, NpcSection.BEHAVIOR, (NpcProperties.MODE_TITLES[template.behavior().mode()] ?: template.behavior().mode()) +
            if (enabled.isEmpty()) " · больше ничего не делает" else " · " + enabled.joinToString(", "))
        SummaryRow(document, NpcSection.INTERACTIONS, interactionSummary(document, handlers))
        SummaryRow(document, NpcSection.INVENTORY, "надето ${template.equipment().slots().count { !it.value.isEmpty }} из 6" +
            if (template.inventory().size() > 0) " · слотов ${template.inventory().size()}" else " · без инвентаря")
        if (document is NpcTemplateDocument) {
            SummaryRow(document, NpcSection.LOGIC, if (handlers.isEmpty()) "кода пока нет" else "обработчиков: ${handlers.size} (${handlers.joinToString(", ") { it.event() }})")
        }
    }

    if (document is NpcInstanceDocument) {
        val paths = document.overridePaths()
        DetailsSection("Отличия от шаблона") {
            if (paths.isEmpty()) {
                Caption("Этот NPC полностью повторяет шаблон. Любое поле, изменённое здесь, станет его личным отличием.")
            } else {
                Caption("Эти поля заданы только для этого NPC. Остальное он берёт из шаблона и обновляется вместе с ним.")
                for (path in paths) {
                    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                        Box(modifier = Modifier.size(UiLength.Px(3f), UiLength.Px(12f)).borderRadius(1f).background(colors.accent))
                        Text(
                            NpcProperties.label(document, path),
                            modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.CAPTION).cursor(UiCursorShape.POINTER)
                                .onClick { document.open(NpcProperties.sectionOf(path)) },
                        )
                        ToolbarButton("undo", null, "Вернуть значение шаблона") { document.reset(path) }
                    }
                }
            }
        }
    } else {
        DetailsSection("Как использовать") {
            Caption("Поставить в мир: «Разместить» → NPC → этот шаблон. Все поставленные NPC обновляются сразу после сохранения шаблона.")
            Caption("Отдельному NPC в мире можно поменять любые поля — кликните по нему в редакторе, отличия сохранятся только для него.")
        }
    }
}

private fun interactionSummary(document: NpcDocument, handlers: List<SmeEdit.Handler>): String {
    val action = document.effective.interaction().onInteract()
    val events = handlers.map { it.event() }
    val click = when {
        action.type() != "none" && action.type() != "script" ->
            (NpcProperties.ACTION_TITLES[action.type()] ?: action.type()).lowercase(Locale.ROOT) + if (action.target().isNotBlank()) " ${action.target()}" else ""
        "interact" in events -> "свой код"
        else -> "ничего"
    }
    val extra = events.filter { it != "interact" }
    return "ПКМ: $click" + if (extra.isEmpty()) "" else " · ещё: " + extra.joinToString(", ")
}

@Composable
private fun SummaryRow(document: NpcDocument, section: NpcSection, text: String) {
    val colors = LocalUiTheme.current.colors
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(4f, 3f)
            .gap(5f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .borderRadius(3f)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(colors.surfaceHover) }
            .onClick { document.open(section) },
    ) {
        Icon(section.icon, 10f, colors.accentHover)
        Column(modifier = Modifier.grow(1f)) {
            Text(section.title, modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY))
            Text(text, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted))
        }
        Icon("chevron_right", 8f, colors.textMuted)
    }
}

private fun shortNumber(value: Double): String =
    if (value == Math.floor(value)) value.toLong().toString() else String.format(Locale.ROOT, "%.2f", value)

@Composable
private fun BehaviorSection(document: NpcDocument) {
    val colors = LocalUiTheme.current.colors
    DetailsSection("Характер") {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Box(modifier = Modifier.grow(1f)) { Caption("Как NPC относится к игроку") }
            OverrideReset(document, "behavior.mode")
        }
        val current = document.string("behavior.mode")
        for (mode in NpcTemplate.MODES) {
            NpcCard(accent = mode == current, onClick = { if (document.editable && mode != current) document.set("behavior.mode", mode) }) {
                Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(5f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    Box(
                        modifier = Modifier.size(UiLength.Px(8f), UiLength.Px(8f)).borderRadius(4f)
                            .background(if (mode == current) colors.accent else 0)
                            .border(1f, if (mode == current) colors.accent else colors.textMuted, 4f),
                    )
                    Column(modifier = Modifier.grow(1f)) {
                        Text(NpcProperties.MODE_TITLES[mode] ?: mode, modifier = Modifier.textWrap(false).fontStyle(bold = mode == current))
                        Caption(NpcProperties.MODE_HINTS[mode] ?: "")
                    }
                }
            }
        }
    }
    DetailsSection("Чем занят") {
        val active = NpcProperties.BEHAVIORS.filter { document.bool(it.enabledPath) }
        val available = NpcProperties.BEHAVIORS.filter { !document.bool(it.enabledPath) }
        if (active.isEmpty()) {
            Caption("Пока ничем: NPC просто стоит. Добавьте занятие ниже.")
        }
        for (kind in active) BehaviorCard(document, kind)
        if (available.isNotEmpty()) {
            Dropdown(
                options = available,
                selected = null,
                onSelect = { kind -> document.set(kind.enabledPath, true) },
                label = { "${it.title} — ${it.description.replaceFirstChar { c -> c.lowercase(Locale.ROOT) }}" },
                placeholder = "+ Добавить занятие…",
                enabled = document.editable,
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
        }
    }
}

@Composable
private fun BehaviorCard(document: NpcDocument, kind: NpcBehaviorKind) {
    NpcCard {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Column(modifier = Modifier.grow(1f)) {
                Text(kind.title, modifier = Modifier.textWrap(false).fontStyle(bold = true))
                Caption(kind.description)
            }
            OverrideReset(document, "behavior.${kind.key}")
            Switch(true, { document.set(kind.enabledPath, false) }, enabled = document.editable)
        }
        for (param in kind.params) ParamRow(document, param)
        when (kind.key) {
            "patrol" -> PatrolBody(document)
            "pickupLoot" -> LabeledRow("Только предмет", "пусто — всё подряд") {
                CommitTextField(document.string("behavior.pickupLoot.item"), document.editable) { document.set("behavior.pickupLoot.item", it.trim()) }
            }
        }
    }
}

@Composable
private fun PatrolBody(document: NpcDocument) {
    val colors = LocalUiTheme.current.colors
    val patrol = document.effective.behavior().patrol()
    val points = patrol.points()
    Checkbox(patrol.loop(), { document.set("behavior.patrol.loop", it) }, label = "Ходить по кругу (иначе туда и обратно)", enabled = document.editable)
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Text("Маршрут", modifier = Modifier.grow(1f).textWrap(false).textStyle(UiTextRole.BODY, colors.textMuted))
        OverrideReset(document, "behavior.patrol.points")
    }
    Caption("Смещения от места появления NPC, в блоках. Пауза — сколько секунд стоять в точке.")
    if (points.isNotEmpty()) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f)) {
            Box(modifier = Modifier.width(UiLength.Px(12f)))
            for (title in listOf("X", "Y", "Z", "пауза, с")) {
                Text(title, modifier = Modifier.grow(1f).textWrap(false).textStyle(UiTextRole.CAPTION, colors.textDisabled))
            }
            Box(modifier = Modifier.width(UiLength.Px(17f)))
        }
    }
    points.forEachIndexed { index, point ->
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Text("${index + 1}", modifier = Modifier.width(UiLength.Px(12f)).textStyle(UiTextRole.CAPTION, colors.textMuted))
            for (axis in 0..3) {
                val value = when (axis) {
                    0 -> point.x()
                    1 -> point.y()
                    2 -> point.z()
                    else -> point.waitTicks() / 20.0
                }
                Box(modifier = Modifier.grow(1f)) {
                    NumberInput(value, 1, document.editable, min = if (axis == 3) 0.0 else -256.0, max = if (axis == 3) 600.0 else 256.0) { next ->
                        document.set("behavior.patrol.points", pointsWith(points) { list ->
                            val p = list[index]
                            list[index] = when (axis) {
                                0 -> NpcTemplate.PatrolPoint(next, p.y(), p.z(), p.waitTicks())
                                1 -> NpcTemplate.PatrolPoint(p.x(), next, p.z(), p.waitTicks())
                                2 -> NpcTemplate.PatrolPoint(p.x(), p.y(), next, p.waitTicks())
                                else -> NpcTemplate.PatrolPoint(p.x(), p.y(), p.z(), (next * 20.0).roundToInt())
                            }
                        }, "patrol:$index:$axis")
                    }
                }
            }
            ToolbarButton("delete", null, "Убрать точку") {
                document.set("behavior.patrol.points", pointsWith(points) { it.removeAt(index) }, null)
            }
        }
    }
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f)) {
        ToolbarButton("add", "Точка", "Добавить точку в двух блоках от последней") {
            val last = points.lastOrNull()
            document.set("behavior.patrol.points", pointsWith(points) {
                it += NpcTemplate.PatrolPoint((last?.x() ?: 0.0) + 2.0, last?.y() ?: 0.0, last?.z() ?: 0.0, 0)
            }, null)
        }
        if (document is NpcInstanceDocument) {
            ToolbarButton("waypoint", "Где я стою", "Добавить точку там, где сейчас стоит игрок") {
                val npc = document.entity() ?: return@ToolbarButton
                val player = Minecraft.getInstance().player ?: return@ToolbarButton
                val home = npc.home()
                document.set("behavior.patrol.points", pointsWith(points) {
                    it += NpcTemplate.PatrolPoint(
                        Math.round((player.x - home.x - 0.5) * 2.0) / 2.0,
                        Math.round(player.y - home.y).toDouble(),
                        Math.round((player.z - home.z - 0.5) * 2.0) / 2.0,
                        0,
                    )
                }, null)
            }
        }
    }
}

private fun pointsWith(points: List<NpcTemplate.PatrolPoint>, edit: (MutableList<NpcTemplate.PatrolPoint>) -> Unit): JsonArray {
    val list = points.toMutableList()
    edit(list)
    val array = JsonArray()
    for (point in list) {
        array.add(JsonObject().also {
            it.addProperty("x", point.x())
            it.addProperty("y", point.y())
            it.addProperty("z", point.z())
            if (point.waitTicks() > 0) it.addProperty("wait", point.waitTicks())
        })
    }
    return array
}

@Composable
private fun InteractionsSection(document: NpcDocument, host: NpcLogicHost) {
    host.version()
    val handlers = remember(document.revision, host.version()) { npcHandlers(document) }
    DetailsSection("Нажатия") {
        ClickCard(document, host, "onInteract", NPC_EVENTS[0], handlers)
        ClickCard(document, host, "onShiftInteract", NPC_EVENTS[1], handlers)
    }
    DetailsSection("События") {
        Caption("Эти события описываются кодом на SME — заготовка создаётся одной кнопкой.")
        for (event in NPC_EVENTS.drop(2)) {
            NpcCard {
                Text(event.title, modifier = Modifier.textWrap(false).fontStyle(bold = true))
                Caption(event.description)
                HandlerRow(document, host, event, handlers, suppressed = false)
            }
        }
    }
}

@Composable
private fun ClickCard(document: NpcDocument, host: NpcLogicHost, key: String, event: NpcEvent, handlers: List<SmeEdit.Handler>) {
    val shift = key == "onShiftInteract"
    val typePath = "interaction.$key.type"
    val targetPath = "interaction.$key.target"
    val raw = document.string(typePath)
    val type = if (raw == "script" || raw.isEmpty()) "none" else raw
    NpcCard {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Text(event.title, modifier = Modifier.grow(1f).textWrap(false).fontStyle(bold = true))
            OverrideReset(document, "interaction.$key")
        }
        Caption(event.description)
        LabeledRow("Сразу сделать") {
            Dropdown(
                options = NpcProperties.QUICK_ACTIONS,
                selected = type,
                onSelect = { next -> document.set(typePath, next) },
                label = { if (it == "none") (if (shift) "Ничего особенного" else "Ничего") else NpcProperties.ACTION_TITLES[it] ?: it },
                enabled = document.editable,
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
        }
        if (type == "dialogue" || type == "shop" || type == "trade" || type == "flow") {
            val target = document.string(targetPath)
            val choices = NpcProperties.targetChoices(type, target)
            val label = when (type) {
                "dialogue" -> "Диалог"
                "shop" -> "Магазин"
                "trade" -> "Обмен"
                else -> "Последовательность"
            }
            LabeledRow(label, if (type == "flow") "id из sequence в .sme" else null) {
                if (choices != null) {
                    Dropdown(
                        options = choices,
                        selected = target,
                        onSelect = { next -> document.set(targetPath, next) },
                        label = { it.ifEmpty { "не выбрано" } },
                        enabled = document.editable,
                        modifier = Modifier.width(UiLength.Percent(100f)),
                    )
                } else {
                    CommitTextField(target, document.editable) { document.set(targetPath, it.trim()) }
                }
            }
            if (choices == null && type != "flow") {
                Caption("В проекте пока нет ни одного объявления этого типа — создайте его в сценарии .sme.")
            }
        }
        if (type == "none" && shift && handlers.none { it.event() == "shift_interact" }) {
            Caption("Без своего обработчика Shift + ПКМ работает как обычный ПКМ.")
        }
        val silent = if (shift) handlers.none { it.event() == "shift_interact" || it.event() == "interact" } else handlers.none { it.event() == event.key }
        if (raw == "script" && silent) {
            Caption("Здесь указана логика .sme, но обработчика ${event.keyword} в коде нет — игрок кликнет, и ничего не произойдёт. Нажмите «Написать код» или выберите быстрое действие.", NPC_WARNING)
        }
        HandlerRow(document, host, event, handlers, suppressed = type != "none")
    }
}

@Composable
private fun HandlerRow(document: NpcDocument, host: NpcLogicHost, event: NpcEvent, handlers: List<SmeEdit.Handler>, suppressed: Boolean) {
    val colors = LocalUiTheme.current.colors
    val handler = handlers.firstOrNull { it.event() == event.key }
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Icon("script", 9f, if (handler != null && !suppressed) colors.accentHover else colors.textDisabled)
        if (handler != null) {
            Text(
                "Свой код: ${event.keyword} · строк: ${handler.endLine() - handler.line() + 1}",
                modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.CAPTION),
            )
            ToolbarButton("edit", "Открыть", "Перейти к обработчику в коде") { host.openHandler(event) }
        } else if (document is NpcTemplateDocument) {
            Text("Своего кода нет", modifier = Modifier.grow(1f).textWrap(false).textStyle(UiTextRole.CAPTION, colors.textMuted))
            ToolbarButton("add", "Написать код", "Создать заготовку ${event.keyword} { } в файле логики и перейти к ней") { host.addHandler(event) }
        } else {
            Text("Своего кода нет — он задаётся в шаблоне", modifier = Modifier.grow(1f).textStyle(UiTextRole.CAPTION, colors.textMuted))
            ToolbarButton("npc", "Шаблон", "Открыть шаблон этого NPC") { host.openLogic() }
        }
    }
    if (handler != null && suppressed) {
        Caption("Код не выполняется, пока выбрано быстрое действие. Чтобы работал он, поставьте «Ничего».", NPC_WARNING)
    }
}

@Composable
private fun LogicSection(document: NpcDocument, host: NpcLogicHost) {
    val colors = LocalUiTheme.current.colors
    host.version()
    val handlers = remember(document.revision, host.version()) { npcHandlers(document) }
    DetailsSection("Обработчики") {
        Caption("Клик — перейти к коду. Сохраняется вместе с шаблоном по Ctrl+S и применяется сразу.")
        for (event in NPC_EVENTS) {
            val handler = handlers.firstOrNull { it.event() == event.key }
            Row(
                modifier = Modifier
                    .width(UiLength.Percent(100f))
                    .padding(4f, 2f)
                    .gap(5f)
                    .alignItems(UiAlign.START, UiAlign.CENTER)
                    .borderRadius(3f)
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(colors.surfaceHover) }
                    .onClick { if (handler != null) host.openHandler(event) else host.addHandler(event) },
            ) {
                Icon(if (handler != null) "script" else "add", 9f, if (handler != null) colors.accentHover else colors.textDisabled)
                Column(modifier = Modifier.grow(1f)) {
                    Text(event.keyword, modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY, if (handler != null) colors.text else colors.textMuted))
                    Text(event.title, modifier = Modifier.textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.CAPTION, colors.textMuted))
                }
                Text(if (handler != null) "стр. ${handler.line()}" else "добавить", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, colors.textDisabled))
            }
        }
    }
    DetailsSection("Шпаргалка") {
        Caption("В обработчиках NPC доступны: self — этот NPC, player — игрок, attacker — кто ударил (on hit / on death).")
        Caption("Ctrl+Пробел в коде покажет подсказки; после точки — все действия объекта.")
        MemberList("self — этот NPC", SmeApi.NPC, "self")
        MemberList("player — игрок", SmeApi.PLAYER, "player")
        GlobalList()
    }
}

@Composable
private fun MemberList(title: String, type: String, prefix: String) {
    var open by remember(title) { mutableStateOf(false) }
    val members = remember(type) { SmeApi.members(type) }
    CollapsibleSection("$title (${members.size})", open, { open = !open }) {
        Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(1f).padding(2f, 2f, 0f, 2f)) {
            for (member in members) MemberRow("$prefix.${member.signature()}", member.doc(), member.awaitable())
        }
    }
}

@Composable
private fun GlobalList() {
    var open by remember { mutableStateOf(false) }
    val members = remember { SmeApi.globals() }
    CollapsibleSection("Функции (${members.size})", open, { open = !open }) {
        Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(1f).padding(2f, 2f, 0f, 2f)) {
            for (member in members) MemberRow(member.signature(), member.doc(), member.awaitable())
        }
    }
}

@Composable
private fun MemberRow(signature: String, doc: String, awaitable: Boolean) {
    val colors = LocalUiTheme.current.colors
    Column(modifier = Modifier.width(UiLength.Percent(100f))) {
        Text(signature, modifier = Modifier.width(UiLength.Percent(100f)).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.CAPTION))
        val note = listOfNotNull(doc.takeIf { it.isNotEmpty() }, if (awaitable) "можно ждать через await" else null).joinToString(" · ")
        if (note.isNotEmpty()) Text(note, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textDisabled))
    }
}

@Composable
private fun InventorySection(document: NpcDocument) {
    DetailsSection("Экипировка") {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Box(modifier = Modifier.grow(1f)) { Caption("Перетащите предмет из списка слева. ПКМ по слоту — снять.") }
            OverrideReset(document, "equipment")
        }
        FlowRow(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f)) {
            for (slot in NpcTemplate.SLOTS) {
                Column(modifier = Modifier.gap(1f).alignItems(UiAlign.CENTER, UiAlign.START)) {
                    ItemSlot(
                        stackId = document.effective.equipment().slot(slot).let { if (it.isEmpty) "" else it.id() },
                        onDrop = { id -> document.set("equipment.$slot", JsonPrimitive(id), null) },
                        onClear = { document.set("equipment.$slot", JsonPrimitive(""), null) },
                    )
                    Text(
                        NpcProperties.SLOT_TITLES[slot] ?: slot,
                        modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, LocalUiTheme.current.colors.textMuted),
                    )
                }
            }
        }
    }
    val size = document.effective.inventory().size()
    DetailsSection("Стартовые предметы") {
        if (size <= 0) {
            Caption("У NPC нет инвентаря. Задайте число слотов выше, чтобы он мог носить и выдавать предметы.")
            return@DetailsSection
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Box(modifier = Modifier.grow(1f)) { Caption("Выдаются NPC при появлении. Клик по предмету слева кладёт его в первый свободный слот.") }
            OverrideReset(document, "inventory.items")
        }
        val items = document.effective.inventory().items()
        for (rowStart in 0 until size step COLUMNS) {
            Row(modifier = Modifier.gap(1f)) {
                for (index in rowStart until minOf(size, rowStart + COLUMNS)) {
                    val stack = items.getOrNull(index)
                    ItemSlot(
                        stackId = if (stack == null || stack.isEmpty) "" else stack.id(),
                        onDrop = { id ->
                            val array = npcInventoryArray(document, size)
                            array.set(index, JsonPrimitive(id))
                            document.set("inventory.items", array, null)
                        },
                        onClear = {
                            val array = npcInventoryArray(document, size)
                            array.set(index, JsonPrimitive(""))
                            document.set("inventory.items", array, null)
                        },
                    )
                }
            }
        }
    }
}

fun npcInventoryArray(document: NpcDocument, size: Int): JsonArray {
    val result = JsonArray()
    val items = document.effective.inventory().items()
    for (index in 0 until size) {
        val stack = items.getOrNull(index)
        result.add(if (stack == null || stack.isEmpty) "" else stack.id())
    }
    return result
}

@Composable
private fun ItemSlot(stackId: String, onDrop: (String) -> Unit, onClear: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Box(
        modifier = Modifier
            .size(UiLength.Px(SLOT), UiLength.Px(SLOT))
            .centerItems()
            .borderRadius(2f)
            .background(0xFF2A2F38.toInt())
            .border(1f, if (stackId.isEmpty()) withAlpha(colors.accent, 0x50) else withAlpha(colors.border, 0x90), 2f)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(withAlpha(colors.accent, 0x40)) }
            .dragOver { background(withAlpha(colors.accent, 0x90)) }
            .onClick { event -> if (event.button == 1 && stackId.isNotEmpty()) onClear() }
            .dropTarget(
                accepts = { payload -> payload is ItemDrag },
                onDrop = { payload, _ ->
                    val drag = payload as? ItemDrag ?: return@dropTarget false
                    onDrop(drag.id)
                    true
                },
            ),
    ) {
        if (stackId.isEmpty()) {
            Icon("add", 8f, withAlpha(colors.textMuted, 0x90))
        } else {
            Item(stackId, tooltip = true, decorations = false, modifier = Modifier.size(UiLength.Px(SLOT - 4f), UiLength.Px(SLOT - 4f)))
        }
    }
}

private val ATTRIBUTE_TITLES = mapOf(
    "minecraft:generic.movement_speed" to "Скорость ходьбы",
    "minecraft:generic.attack_damage" to "Урон",
    "minecraft:generic.armor" to "Броня",
    "minecraft:generic.armor_toughness" to "Прочность брони",
    "minecraft:generic.knockback_resistance" to "Устойчивость к отбрасыванию",
    "minecraft:generic.attack_knockback" to "Сила отбрасывания",
    "minecraft:generic.follow_range" to "Дальность преследования",
    "minecraft:generic.attack_speed" to "Скорость атаки",
)

private fun attributeTitle(id: String): String = ATTRIBUTE_TITLES[id] ?: id.substringAfter(':').removePrefix("generic.")

@Composable
private fun AttributesSection(document: NpcDocument) {
    val colors = LocalUiTheme.current.colors
    DetailsSection("Боевые и прочие атрибуты") {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Box(modifier = Modifier.grow(1f)) { Caption("Задавайте только то, что должно отличаться от обычного. Убранный атрибут возвращается к значению по умолчанию.") }
            OverrideReset(document, "stats.attributes")
        }
        val attributes = document.effective.stats().attributes()
        for ((id, value) in attributes) {
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Text(attributeTitle(id), modifier = Modifier.width(UiLength.Px(112f)).textStyle(UiTextRole.BODY, colors.textMuted).textOverflow(UiTextOverflow.ELLIPSIS))
                Box(modifier = Modifier.grow(1f)) {
                    NumberInput(value, 3, document.editable) { next ->
                        document.set("stats.attributes", attributesWith(attributes) { it.addProperty(id, next) }, "attr:$id")
                    }
                }
                ToolbarButton("delete", null, "Убрать — вернётся значение по умолчанию") {
                    document.set("stats.attributes", attributesWith(attributes) { it.remove(id) }, null)
                }
            }
        }
        val available = remember(attributes.keys) {
            ForgeRegistries.ATTRIBUTES.entries
                .map { it.key.location().toString() }
                .filter { it !in attributes && it != "minecraft:generic.max_health" }
                .sortedBy { (if (it in ATTRIBUTE_TITLES) "0" else "1") + it }
        }
        Dropdown(
            options = available,
            selected = null,
            onSelect = { id ->
                val attribute = ForgeRegistries.ATTRIBUTES.getValue(ResourceLocation(id))
                val default = attribute?.defaultValue ?: 0.0
                document.set("stats.attributes", attributesWith(attributes) { it.addProperty(id, default) }, null)
            },
            label = { if (it in ATTRIBUTE_TITLES) attributeTitle(it) else "${attributeTitle(it)} ($it)" },
            placeholder = "+ Добавить атрибут…",
            enabled = document.editable,
            modifier = Modifier.width(UiLength.Percent(100f)),
        )
    }
}

private fun attributesWith(attributes: Map<String, Double>, edit: (JsonObject) -> Unit): JsonObject {
    val json = JsonObject()
    attributes.forEach { (id, value) -> json.addProperty(id, value) }
    edit(json)
    return json
}

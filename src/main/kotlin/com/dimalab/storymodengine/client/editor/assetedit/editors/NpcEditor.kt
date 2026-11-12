package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.editor.assetedit.AssetDocuments
import com.dimalab.storymodengine.client.editor.assetedit.AssetEditorParts
import com.dimalab.storymodengine.client.editor.assetedit.BigToolButton
import com.dimalab.storymodengine.client.editor.assetedit.EmptyHint
import com.dimalab.storymodengine.client.editor.assetedit.HeaderLabel
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assetedit.ToolbarButton
import com.dimalab.storymodengine.client.editor.assetedit.ToolbarDivider
import com.dimalab.storymodengine.client.editor.assetedit.docs.NpcDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.NpcInstanceDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.NpcProperties
import com.dimalab.storymodengine.client.editor.assetedit.docs.NpcSection
import com.dimalab.storymodengine.client.editor.assetedit.docs.NpcTemplateDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.ScriptDocument
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Entity
import com.dimalab.storymodengine.client.ui.FlowRow
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiEntityRotation
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.centerItems
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.fontStyle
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
import com.dimalab.storymodengine.api.entity.NpcAnimationMode
import com.dimalab.storymodengine.common.entity.ModEntities
import com.dimalab.storymodengine.common.entity.npc.NpcEntity
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplate
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplateApplier
import com.dimalab.storymodengine.common.scripting.SmeEdit
import com.google.gson.JsonPrimitive
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import java.util.Locale

private class NpcUi(val document: NpcDocument) : NpcLogicHost {
    var preview: NpcEntity? = null
    var previewLevel: Any? = null
    var created = System.nanoTime()
    var script by mutableStateOf<ScriptDocument?>(null)
    var edits by mutableStateOf(0)

    private val template: NpcTemplateDocument? get() = document as? NpcTemplateDocument

    override fun version(): Int = edits + (script?.buffer?.version ?: 0)

    fun logicExists(): Boolean {
        val owner = template ?: return false
        val id = owner.logicFileId
        return ProjectPack.containsData(id) || ScriptDocument.hasDraft(id) ||
            Minecraft.getInstance().singleplayerServer?.resourceManager?.getResource(id)?.isPresent == true
    }

    fun script(create: Boolean): ScriptDocument? {
        script?.let { return it }
        val owner = template ?: return null
        val existed = logicExists()
        if (!existed) {
            if (!create) return null
            ScriptDocument.putDraft(owner.logicFileId, logicTemplate(owner))
        }
        val entry = owner.scriptEntry()
        val acquired = AssetDocuments.acquire(entry) as? ScriptDocument
        if (acquired == null) {
            AssetDocuments.release(entry.key)
            return null
        }
        acquired.onEdited = {
            owner.markScriptChanged()
            edits++
        }
        owner.script = acquired
        script = acquired
        if (!existed) owner.markScriptChanged()
        return acquired
    }

    fun release() {
        val held = script ?: return
        held.onEdited = null
        template?.let { if (it.script === held) it.script = null }
        AssetDocuments.release(held.entry.key)
        script = null
    }

    override fun addHandler(event: NpcEvent) {
        val owner = template ?: return
        val held = script(create = true)
        if (held == null) {
            EditorNotifications.error("Не получилось", "Не удалось открыть файл логики этого NPC")
            return
        }
        val id = owner.templateId.toString()
        val source = held.buffer.text()
        if (SmeEdit.npcHandlers(source, id).none { it.event() == event.key }) {
            val insertion = SmeEdit.addNpcHandler(source, id, event.key)
            if (insertion == null) {
                EditorNotifications.error("Не получилось", "В файле логики нет блока story { } — добавьте его вручную")
                document.open(NpcSection.LOGIC)
                return
            }
            held.buffer.moveTo(insertion.line(), insertion.column())
            held.buffer.insert(insertion.text())
            held.buffer.moveTo(insertion.caretLine(), insertion.caretColumn())
            edits++
        }
        openHandler(event)
    }

    override fun openHandler(event: NpcEvent) {
        val owner = template
        if (owner == null) {
            openLogic()
            return
        }
        script(create = false)
        ScriptNavigation.request(owner.logicFileId, "on", event.key)
        document.open(NpcSection.LOGIC)
    }

    override fun openLogic() {
        val instance = document as? NpcInstanceDocument
        if (instance != null) instance.openTemplate() else document.open(NpcSection.LOGIC)
    }
}

private fun logicTemplate(document: NpcTemplateDocument): String {
    val story = "npc_" + document.templateId.path.replace('/', '_')
    return """
        |story $story {
        |
        |    npc "${document.templateId}" {
        |    }
        |}
        |""".trimMargin()
}

@Composable
fun rememberNpcParts(document: NpcDocument): AssetEditorParts {
    if (document.error != null) return AssetEditorParts(viewport = { EmptyHint(document.error ?: "") })
    val ui = remember(document) { NpcUi(document) }
    DisposableEffect(document) {
        onDispose { ui.release() }
    }
    document.revision
    val template = document as? NpcTemplateDocument
    val instance = document as? NpcInstanceDocument
    val section = if (document.section == NpcSection.LOGIC && template == null) NpcSection.INTERACTIONS else document.section
    return AssetEditorParts(
        actions = {
            if (template != null) {
                BigToolButton("script", "Логика", "Код .sme этого NPC: что он делает в ответ на действия игрока", active = section == NpcSection.LOGIC) {
                    document.open(NpcSection.LOGIC)
                }
            }
            if (instance != null) {
                BigToolButton("npc", "Шаблон", "Открыть шаблон этого NPC", enabled = instance.templateId != null) { instance.openTemplate() }
                BigToolButton("export", "В шаблон", "Перенести отличия этого NPC в шаблон — их получат все NPC шаблона",
                    enabled = instance.templateId != null && instance.overrides().size() > 0) { instance.pushToTemplate() }
                BigToolButton("revert", "Сбросить", "Убрать все отличия: NPC снова полностью повторяет шаблон", enabled = instance.overrides().size() > 0) { instance.resetAll() }
                ToolbarDivider()
                BigToolButton("add", "Новый шаблон", "Создать шаблон из этого NPC и привязать к нему") {
                    val base = instance.entity()?.scriptName()?.takeIf { it.isNotBlank() } ?: "npc_${instance.uuid.toString().take(8)}"
                    instance.createTemplateFromNpc(base.lowercase(Locale.ROOT).map { if (it in 'a'..'z' || it in '0'..'9' || it == '_') it else '_' }.joinToString(""))
                }
            }
        },
        header = { NpcHeader(document, section) },
        left = { NpcNavigation(document, ui, section) },
        leftTitle = "Разделы",
        viewport = {
            if (template != null && section == NpcSection.LOGIC) NpcLogicPane(ui) else NpcPreview(document, ui)
        },
        bottom = if (section == NpcSection.APPEARANCE) ({ ClipStrip(document) }) else null,
        bottomTitle = "Анимации модели",
        details = { NpcSectionDetails(document, ui) },
    )
}

@Composable
private fun NpcHeader(document: NpcDocument, section: NpcSection) {
    val colors = LocalUiTheme.current.colors
    Icon(section.icon, 10f, colors.accentHover)
    Text(section.title, modifier = Modifier.textWrap(false).fontStyle(bold = true))
    HeaderLabel(section.hint, fixed = false)
    Box(modifier = Modifier.grow(1f))
    HeaderLabel(
        when {
            document is NpcInstanceDocument && document.templateId == null -> "NPC без шаблона"
            document is NpcInstanceDocument -> "один NPC в мире · шаблон ${document.templateId}"
            else -> "шаблон · Ctrl+S обновит всех его NPC"
        },
    )
}

@Composable
private fun NpcNavigation(document: NpcDocument, ui: NpcUi, current: NpcSection) {
    val colors = LocalUiTheme.current.colors
    ui.version()
    val handlers = remember(document.revision, ui.version()) { npcHandlers(document) }
    val problems = remember(document.revision, ui.version()) { npcProblems(document, handlers) }
    val overrides = (document as? NpcInstanceDocument)?.overridePaths().orEmpty()
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        Column(modifier = Modifier.width(UiLength.Percent(100f)).padding(3f).gap(1f)) {
            for (section in NpcSection.entries) {
                if (section == NpcSection.LOGIC && document !is NpcTemplateDocument) continue
                val selected = section == current
                val warnings = problems.count { it.section == section }
                val changed = overrides.count { section.owns(it) }
                Row(
                    modifier = Modifier
                        .width(UiLength.Percent(100f))
                        .padding(6f, 4f)
                        .gap(6f)
                        .alignItems(UiAlign.START, UiAlign.CENTER)
                        .borderRadius(3f)
                        .background(if (selected) withAlpha(colors.accent, 0x60) else 0)
                        .cursor(UiCursorShape.POINTER)
                        .hovered { background(if (selected) withAlpha(colors.accent, 0x80) else colors.surfaceHover) }
                        .onClick { document.open(section) },
                ) {
                    Icon(section.icon, 11f, if (selected) colors.text else colors.textMuted)
                    Text(
                        section.title,
                        modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.BODY, if (selected) colors.text else colors.textMuted),
                    )
                    if (changed > 0) NavBadge(changed.toString(), colors.accent)
                    if (warnings > 0) NavBadge("!", NPC_WARNING)
                    if (section == NpcSection.LOGIC && handlers.isNotEmpty()) NavBadge(handlers.size.toString(), colors.textMuted)
                }
            }
        }
        if (current == NpcSection.INVENTORY) {
            Row(
                modifier = Modifier.width(UiLength.Percent(100f)).padding(6f, 3f).background(colors.surfaceRaised)
                    .border(1f, withAlpha(colors.border, 0x40), 0f),
            ) {
                Text("Предметы", modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY, colors.textMuted).fontStyle(bold = true))
            }
            Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
                ItemPalette { id -> quickEquip(document, id) }
            }
        } else if (document is NpcInstanceDocument && overrides.isNotEmpty()) {
            Box(modifier = Modifier.grow(1f))
            Text(
                "Цифра — сколько полей раздела отличается от шаблона",
                modifier = Modifier.width(UiLength.Percent(100f)).padding(6f).textStyle(UiTextRole.CAPTION, colors.textDisabled),
            )
        }
    }
}

@Composable
private fun NavBadge(text: String, color: Int) {
    Box(modifier = Modifier.padding(4f, 0f).centerItems().borderRadius(6f).background(withAlpha(color, 0x38))) {
        Text(text, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, color))
    }
}

private fun quickEquip(document: NpcDocument, id: String) {
    val size = document.effective.inventory().size()
    if (size > 0) {
        val items = npcInventoryArray(document, size)
        val free = (0 until size).firstOrNull { items[it].asString.isBlank() }
        if (free != null) {
            items.set(free, JsonPrimitive(id))
            document.set("inventory.items", items, null)
            return
        }
    }
    document.set("equipment.mainhand", JsonPrimitive(id), null)
}

@Composable
private fun NpcLogicPane(ui: NpcUi) {
    val colors = LocalUiTheme.current.colors
    val script = ui.script ?: remember(ui) { if (ui.logicExists()) ui.script(create = false) else null } ?: ui.script
    if (script == null) {
        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).centerItems()) {
            Column(modifier = Modifier.width(UiLength.Px(300f)).gap(6f).alignItems(UiAlign.CENTER, UiAlign.START)) {
                Icon("script", 22f, colors.textDisabled)
                Text("У этого NPC пока нет своего кода", modifier = Modifier.textWrap(false).fontStyle(bold = true))
                Text(
                    "Код нужен, когда быстрых действий мало: проверить предметы у игрока, ответить на удар, выдать квест по условию.",
                    modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
                )
                ToolbarButton("add", "Написать, что делать по ПКМ", "Создать файл логики с заготовкой on interact { }", primary = true) {
                    ui.addHandler(NPC_EVENTS[0])
                }
            }
        }
        return
    }
    Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) { ScriptCodePane(script) }
}

private fun previewEntity(ui: NpcUi): NpcEntity? {
    val level = Minecraft.getInstance().level ?: return null
    if (ui.preview == null || ui.previewLevel !== level) {
        ui.preview = ModEntities.NPC.get().create(level)
        ui.previewLevel = level
        ui.created = System.nanoTime()
    }
    return ui.preview
}

private fun syncPreview(npc: NpcEntity, template: NpcTemplate) {
    val a = template.appearance()
    npc.setModelName(a.model().ifBlank { "player_model" })
    npc.setSkinOwner(a.skin())
    npc.customName = if (a.displayName().isBlank()) null else Component.literal(a.displayName())
    npc.setNpcScale(a.scale())
    if (a.bodyWidth() > 0f) npc.setBodyWidth(a.bodyWidth()) else npc.resetBodyWidth()
    npc.setAnimation(a.animation())
    npc.setAnimationMode(NpcAnimationMode.valueOf(a.animationMode().uppercase(Locale.ROOT)))
    npc.setGlowingTag(a.glowing())
    for (slot in NpcTemplate.SLOTS) {
        npc.setItemSlot(NpcTemplateApplier.slotOf(slot), template.equipment().slot(slot).toStack())
    }
    npc.setOnGround(true)
}

@Composable
private fun NpcPreview(document: NpcDocument, ui: NpcUi) {
    val colors = LocalUiTheme.current.colors
    val npc = previewEntity(ui)
    if (npc == null) {
        EmptyHint("Превью доступно в мире")
        return
    }
    val template = document.effective
    remember(document.revision, npc) { syncPreview(npc, template) }
    LaunchedEffect(npc) {
        while (true) {
            withFrameNanos { }
            npc.tickCount = ((System.nanoTime() - ui.created) / 50_000_000L).toInt()
        }
    }
    Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).background(0xFF1A1E25.toInt())) {
        Entity(
            npc,
            rotation = UiEntityRotation.Drag(25f, 8f),
            clip = document.previewClip,
            clipMode = NpcAnimationMode.LOOP,
            modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).cursor(UiCursorShape.RESIZE_ALL),
        )
        Column(modifier = Modifier.align(UiAlign.START, UiAlign.START).padding(10f).gap(2f)) {
            Text(template.appearance().displayName().ifBlank { "Без имени" }, modifier = Modifier.textWrap(false).fontStyle(bold = true))
            Text(
                (document.templateId?.toString() ?: "без шаблона") + if (document is NpcInstanceDocument) " · NPC в мире" else " · шаблон",
                modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
        Text(
            if (document.previewClip != null) "Играет клип «${document.previewClip}»" else "Тяните мышью, чтобы повернуть",
            modifier = Modifier.align(UiAlign.START, UiAlign.END).padding(10f).textWrap(false).textStyle(UiTextRole.CAPTION, colors.textMuted),
        )
        Text(
            "${short(npc.bbWidth.toDouble())} × ${short(npc.bbHeight.toDouble())} блока",
            modifier = Modifier.align(UiAlign.END, UiAlign.END).padding(10f).textWrap(false).textStyle(UiTextRole.CAPTION, colors.textMuted),
        )
    }
}

private fun short(value: Double): String =
    if (value == Math.floor(value)) value.toLong().toString() else String.format(Locale.ROOT, "%.2f", value)

@Composable
private fun ClipStrip(document: NpcDocument) {
    val colors = LocalUiTheme.current.colors
    val model = document.effective.appearance().model()
    val clips = remember(model) { NpcProperties.clips(model) }
    if (clips.isEmpty()) {
        Text(
            "У модели «$model» нет отдельных клипов — она двигается сама: ходьба, стойка, атака.",
            modifier = Modifier.padding(8f).textStyle(UiTextRole.CAPTION, colors.textMuted),
        )
        return
    }
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(6f).gap(4f)) {
        Text(
            "Клик — посмотреть в превью. ПКМ — сделать постоянным клипом NPC (рамка).",
            modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted),
        )
        FlowRow(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f)) {
            val main = document.effective.appearance().animation()
            for (clip in clips) {
                val playing = document.previewClip == clip
                Row(
                    modifier = Modifier
                        .padding(7f, 3f)
                        .gap(4f)
                        .alignItems(UiAlign.START, UiAlign.CENTER)
                        .borderRadius(9f)
                        .background(if (playing) withAlpha(colors.accent, 0x90) else 0xFF2A2F38.toInt())
                        .border(1f, if (clip == main) colors.accent else withAlpha(colors.border, 0x60), 9f)
                        .cursor(UiCursorShape.POINTER)
                        .hovered { background(withAlpha(colors.accent, 0x50)) }
                        .onClick { event ->
                            if (event.button == 1) {
                                document.set("appearance.animation", if (clip == main) "" else clip)
                            } else {
                                document.previewClip = if (playing) null else clip
                            }
                        },
                ) {
                    Icon(if (playing) "pause" else "play", 8f, colors.text)
                    Text(clip, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION))
                }
            }
        }
    }
}

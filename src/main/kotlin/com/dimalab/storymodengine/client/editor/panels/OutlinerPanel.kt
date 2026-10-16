package com.dimalab.storymodengine.client.editor.panels

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.editor.EditorSceneState
import com.dimalab.storymodengine.client.editor.EditorSelection
import com.dimalab.storymodengine.client.editor.viewport.EditorCamera
import com.dimalab.storymodengine.client.editor.viewport.EditorWorldOps
import com.dimalab.storymodengine.client.editor.history.EditorAlign
import com.dimalab.storymodengine.client.editor.history.EditorClipboard
import com.dimalab.storymodengine.client.editor.history.TransformPart
import com.dimalab.storymodengine.client.editor.prefab.Prefabs
import com.dimalab.storymodengine.client.ui.centerItems
import com.dimalab.storymodengine.client.ui.UiRadius
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.ContextMenu
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LazyColumn
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.Tooltip
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiDragOffer
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiMenuBuilder
import com.dimalab.storymodengine.client.ui.UiPoint
import com.dimalab.storymodengine.client.ui.UiPopupAlignment
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.autoFocus
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.dragOver
import com.dimalab.storymodengine.client.ui.dragSource
import com.dimalab.storymodengine.client.ui.dropTarget
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.items
import com.dimalab.storymodengine.client.ui.menu
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onContextMenu
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.rememberLazyListState
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.common.actor.ActorKind
import com.dimalab.storymodengine.common.actor.SmeActorEntity
import com.dimalab.storymodengine.common.entity.custom.ModelEntity
import com.dimalab.storymodengine.common.entity.npc.NpcEntity
import kotlinx.coroutines.isActive
import net.minecraft.client.Minecraft
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraftforge.registries.ForgeRegistries
import java.util.Locale
import java.util.UUID
import kotlin.math.sqrt

enum class OutlinerGroup(val title: String, val icon: String, val color: Int) {
    NPC("NPC", "npc", 0xFFE8A3C8.toInt()),
    PROPS("Пропы", "model", 0xFF6BD68A.toInt()),
    LIGHT("Свет", ActorKind.LIGHT.icon(), ActorKind.LIGHT.color()),
    SOUND("Звук", ActorKind.SOUND.icon(), ActorKind.SOUND.color()),
    PARTICLE("Частицы", ActorKind.PARTICLE.icon(), ActorKind.PARTICLE.color()),
    ZONE("Зоны", ActorKind.ZONE.icon(), ActorKind.ZONE.color()),
    TRIGGER("Триггеры", ActorKind.TRIGGER.icon(), ActorKind.TRIGGER.color()),
    CAMERA("Камеры", ActorKind.CAMERA.icon(), ActorKind.CAMERA.color()),
    WAYPOINT("Точки пути", ActorKind.WAYPOINT.icon(), ActorKind.WAYPOINT.color()),
    VFX("Эффекты", ActorKind.VFX.icon(), ActorKind.VFX.color()),
    VIDEO("Видео-экраны", ActorKind.VIDEO.icon(), ActorKind.VIDEO.color()),
    CREATURES("Существа", "item", 0xFF8A94A6.toInt()),
}

class OutlinerDrag(val entityIds: List<Int>)

private data class OutlinerRow(
    val id: Int,
    val uuid: UUID,
    val name: String,
    val type: String,
    val group: OutlinerGroup,
    val distance: Float,
    val folder: String?,
    val hidden: Boolean,
    val locked: Boolean,
)

private sealed interface OutlinerItem {
    val key: String

    data class GroupHeader(val group: OutlinerGroup, val count: Int) : OutlinerItem {
        override val key: String get() = "group:${group.name}"
    }

    data class FolderHeader(val name: String, val count: Int) : OutlinerItem {
        override val key: String get() = "folder:$name"
    }

    data class EntityItem(val row: OutlinerRow, val depth: Int) : OutlinerItem {
        override val key: String get() = "entity:${row.id}"
    }
}

private object OutlinerState {
    var search by mutableStateOf("")
    var filter by mutableStateOf<OutlinerGroup?>(null)
    val collapsed = mutableStateMapOf<String, Boolean>()
    var renamingId by mutableStateOf<Int?>(null)
    var renamingFolder by mutableStateOf<String?>(null)
    var anchorId: Int? = null
}

private fun entitiesOf(ids: List<Int>): List<Entity> = ids.mapNotNull { entityOf(it) }

private fun moveToFolder(ids: List<Int>, folder: String?) {
    val targets = entitiesOf(ids)
    if (targets.isEmpty()) return
    EditorSceneState.record(if (folder == null) "Убрать из папки" else "В папку: $folder") {
        targets.forEach { EditorSceneState.setFolder(it, folder) }
    }
}

fun outlinerName(entity: Entity): String = when (entity) {
    is SmeActorEntity -> entity.actorName().ifEmpty { entity.kind().title() }
    is ModelEntity -> if (entity.hasCustomName()) entity.customName!!.string else entity.modelName().ifEmpty { "Проп" }
    else -> entity.displayName.string
}

fun outlinerGroup(entity: Entity): OutlinerGroup? = when (entity) {
    is Player -> null
    is NpcEntity -> OutlinerGroup.NPC
    is ModelEntity -> OutlinerGroup.PROPS
    is SmeActorEntity -> when (entity.kind()) {
        ActorKind.LIGHT -> OutlinerGroup.LIGHT
        ActorKind.SOUND -> OutlinerGroup.SOUND
        ActorKind.PARTICLE -> OutlinerGroup.PARTICLE
        ActorKind.ZONE -> OutlinerGroup.ZONE
        ActorKind.TRIGGER -> OutlinerGroup.TRIGGER
        ActorKind.CAMERA -> OutlinerGroup.CAMERA
        ActorKind.WAYPOINT -> OutlinerGroup.WAYPOINT
        ActorKind.VFX -> OutlinerGroup.VFX
        ActorKind.VIDEO -> OutlinerGroup.VIDEO
    }
    is LivingEntity -> OutlinerGroup.CREATURES
    else -> null
}

private fun typeLabel(entity: Entity): String = when (entity) {
    is SmeActorEntity -> entity.kind().title()
    is ModelEntity -> "Проп · " + entity.modelName()
    else -> ForgeRegistries.ENTITY_TYPES.getKey(entity.type)?.toString() ?: entity.type.descriptionId
}

private fun scan(): List<OutlinerRow> {
    val minecraft = Minecraft.getInstance()
    val level = minecraft.level ?: return emptyList()
    val camera = minecraft.gameRenderer.mainCamera.position
    val rows = ArrayList<OutlinerRow>()
    for (entity in level.entitiesForRendering()) {
        val group = outlinerGroup(entity) ?: continue
        val distance = sqrt(entity.distanceToSqr(camera)).toFloat()
        if (distance > SCAN_RADIUS) continue
        rows += OutlinerRow(
            entity.id, entity.uuid, outlinerName(entity), typeLabel(entity), group, distance,
            EditorSceneState.folderOf(entity), EditorSceneState.isHidden(entity), EditorSceneState.isLocked(entity),
        )
    }
    rows.sortWith(compareBy<OutlinerRow> { it.group.ordinal }.thenBy { it.name.lowercase(Locale.ROOT) })
    return rows
}

private fun entityOf(id: Int): Entity? = Minecraft.getInstance().level?.getEntity(id)

@Composable
fun OutlinerPanel() {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val state = OutlinerState
    var rows by remember { mutableStateOf(emptyList<OutlinerRow>()) }
    var menuAt by remember { mutableStateOf<UiPoint?>(null) }
    var menuBuilder by remember { mutableStateOf<(UiMenuBuilder.() -> Unit)?>(null) }
    val revision = EditorSceneState.revision
    val listState = rememberLazyListState()

    LaunchedEffect(revision) {
        var last = 0L
        rows = scan()
        while (isActive) {
            val now = withFrameNanos { it }
            if (now - last < 500_000_000L) continue
            last = now
            val next = scan()
            if (next != rows) rows = next
        }
    }

    val query = state.search.trim().lowercase(Locale.ROOT)
    val filtered = rows.filter { row ->
        (state.filter == null || row.group == state.filter) &&
            (query.isEmpty() || row.name.lowercase(Locale.ROOT).contains(query) || row.type.lowercase(Locale.ROOT).contains(query) ||
                (row.folder?.lowercase(Locale.ROOT)?.contains(query) == true))
    }
    val items = ArrayList<OutlinerItem>()
    if (query.isNotEmpty()) {
        filtered.forEach { items += OutlinerItem.EntityItem(it, 0) }
    } else {
        val folders = EditorSceneState.folderNames()
        for (folder in folders) {
            val members = filtered.filter { it.folder == folder }
            items += OutlinerItem.FolderHeader(folder, members.size)
            if (state.collapsed["folder:$folder"] != true) members.forEach { items += OutlinerItem.EntityItem(it, 1) }
        }
        for (group in OutlinerGroup.values()) {
            val members = filtered.filter { it.group == group && (it.folder == null || it.folder !in folders) }
            if (members.isEmpty()) continue
            items += OutlinerItem.GroupHeader(group, members.size)
            if (state.collapsed["group:${group.name}"] != true) members.take(MAX_GROUP_ROWS).forEach { items += OutlinerItem.EntityItem(it, 1) }
        }
    }

    val visibleIds = items.mapNotNull { (it as? OutlinerItem.EntityItem)?.row?.id }

    fun select(event: com.dimalab.storymodengine.client.ui.UiEvent, id: Int) {
        val ctrl = (event.modifiers and org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL) != 0
        val shift = (event.modifiers and org.lwjgl.glfw.GLFW.GLFW_MOD_SHIFT) != 0
        val anchor = state.anchorId
        when {
            shift && anchor != null && anchor in visibleIds -> {
                val from = visibleIds.indexOf(anchor)
                val to = visibleIds.indexOf(id)
                val range = visibleIds.subList(minOf(from, to), maxOf(from, to) + 1)
                if (ctrl) EditorSelection.add(range) else EditorSelection.set(range.filter { it != id } + id)
            }
            ctrl -> {
                EditorSelection.toggle(id)
                state.anchorId = id
            }
            else -> {
                EditorSelection.entityId = id
                state.anchorId = id
            }
        }
    }

    fun openMenu(event: com.dimalab.storymodengine.client.ui.UiEvent, builder: UiMenuBuilder.() -> Unit): Boolean {
        menuBuilder = builder
        menuAt = UiPoint(event.x, event.y)
        return true
    }

    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        Row(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .padding(UiSpacing.XS, UiSpacing.XS)
                .gap(UiSpacing.XS)
                .alignItems(UiAlign.START, UiAlign.CENTER),
        ) {
            Dropdown(
                options = listOf<OutlinerGroup?>(null) + OutlinerGroup.values(),
                selected = state.filter,
                onSelect = { state.filter = it },
                label = { it?.title ?: "Все типы" },
                placeholder = "Все типы",
                modifier = Modifier.width(UiLength.Px(96f)),
            )
            TextField(state.search, { state.search = it }, placeholder = "Поиск…", modifier = Modifier.grow(1f).width(UiLength.Auto))
            Tooltip("Новая папка", delayMillis = 300L, alignment = UiPopupAlignment.BELOW_END) {
                Box(
                    modifier = Modifier
                        .size(UiLength.Px(theme.metrics.controlHeightSmall), UiLength.Px(theme.metrics.controlHeightSmall))
                        .centerItems()
                        .borderRadius(UiRadius.SM)
                        .cursor(UiCursorShape.POINTER)
                        .hovered { background(colors.surfaceHover) }
                        .onClick { state.renamingFolder = EditorSceneState.createFolder() },
                ) {
                    Icon("folder_add", theme.metrics.iconSmall, colors.textMuted)
                }
            }
        }
        Row(
            modifier = Modifier
                .size(UiLength.Percent(100f), UiLength.Px(theme.metrics.rowHeight))
                .padding(UiSpacing.XS, 0f)
                .gap(UiSpacing.XS)
                .alignItems(UiAlign.START, UiAlign.CENTER)
                .background(colors.surfaceRaised),
        ) {
            Box(modifier = Modifier.size(UiLength.Px(TOGGLE_COLUMN * 2f), UiLength.Px(1f)))
            Text("Объект", modifier = Modifier.grow(1f).textWrap(false).textStyle(UiTextRole.CAPTION, colors.textMuted))
            Text("Тип", modifier = Modifier.width(UiLength.Px(TYPE_COLUMN)).textWrap(false).textStyle(UiTextRole.CAPTION, colors.textMuted))
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.width(UiLength.Percent(100f)).grow(1f),
        ) {
            items(items, key = { it.key }) { item ->
                when (item) {
                    is OutlinerItem.GroupHeader -> GroupHeaderRow(item, onMenu = ::openMenu)
                    is OutlinerItem.FolderHeader -> FolderHeaderRow(item, onMenu = ::openMenu)
                    is OutlinerItem.EntityItem -> EntityRow(item, onSelect = ::select, onMenu = ::openMenu)
                }
            }
        }
        Row(
            modifier = Modifier
                .size(UiLength.Percent(100f), UiLength.Px(theme.metrics.rowHeight))
                .padding(UiSpacing.XS, 0f)
                .alignItems(UiAlign.SPACE_BETWEEN, UiAlign.CENTER)
                .background(colors.surfaceRaised),
        ) {
            Text(
                "${filtered.size} объектов",
                modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
            Text(
                if (EditorSelection.count > 0) "выделено ${EditorSelection.count}" else "радиус ${SCAN_RADIUS.toInt()} бл.",
                modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
    }

    val builder = menuBuilder
    if (menuAt != null && builder != null) {
        ContextMenu(position = menuAt, onDismiss = { menuAt = null }, menu = menu(builder))
    }
}

@Composable
private fun HeaderChevron(key: String) {
    val colors = LocalUiTheme.current.colors
    Icon(if (OutlinerState.collapsed[key] == true) "chevron_right" else "chevron_down", 8f, colors.textMuted)
}

@Composable
private fun GroupHeaderRow(item: OutlinerItem.GroupHeader, onMenu: (com.dimalab.storymodengine.client.ui.UiEvent, UiMenuBuilder.() -> Unit) -> Boolean) {
    val colors = LocalUiTheme.current.colors
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(4f, 3f)
            .gap(4f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(colors.surfaceHover) }
            .onClick { OutlinerState.collapsed[item.key] = OutlinerState.collapsed[item.key] != true }
            .dropTarget(accepts = { it is OutlinerDrag }, onDrop = { payload, _ ->
                moveToFolder((payload as OutlinerDrag).entityIds, null)
                true
            })
            .dragOver { background(withAlpha(colors.accent, 0x50)) },
    ) {
        HeaderChevron(item.key)
        Icon(item.group.icon, 10f, item.group.color)
        Text(item.group.title, modifier = Modifier.grow(1f).fontStyle(bold = true).textOverflow(UiTextOverflow.ELLIPSIS))
        Text(item.count.toString(), modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
    }
}

@Composable
private fun FolderHeaderRow(item: OutlinerItem.FolderHeader, onMenu: (com.dimalab.storymodengine.client.ui.UiEvent, UiMenuBuilder.() -> Unit) -> Boolean) {
    val colors = LocalUiTheme.current.colors
    val renaming = OutlinerState.renamingFolder == item.name
    var buffer by remember(item.name, renaming) { mutableStateOf(item.name) }
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(4f, 3f)
            .gap(4f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(colors.surfaceHover) }
            .onClick { OutlinerState.collapsed[item.key] = OutlinerState.collapsed[item.key] != true }
            .onContextMenu { event ->
                onMenu(event) {
                    item("Переименовать папку") { OutlinerState.renamingFolder = item.name }
                    item("Удалить папку") { EditorSceneState.deleteFolder(item.name) }
                }
            }
            .dropTarget(accepts = { it is OutlinerDrag }, onDrop = { payload, _ ->
                moveToFolder((payload as OutlinerDrag).entityIds, item.name)
                true
            })
            .dragOver { background(withAlpha(colors.accent, 0x50)).border(1f, colors.accent, 3f) },
    ) {
        HeaderChevron(item.key)
        Icon(if (OutlinerState.collapsed[item.key] == true) "folder" else "folder_open", 10f, 0xFFE0B35A.toInt())
        if (renaming) {
            fun commit() {
                EditorSceneState.renameFolder(item.name, buffer)
                OutlinerState.renamingFolder = null
            }
            TextField(
                buffer, { buffer = it },
                onSubmit = { commit() },
                onFocusChange = { focused -> if (!focused && OutlinerState.renamingFolder == item.name) commit() },
                modifier = Modifier.grow(1f).width(UiLength.Auto).autoFocus(),
            )
        } else {
            Text(item.name, modifier = Modifier.grow(1f).fontStyle(bold = true).textOverflow(UiTextOverflow.ELLIPSIS))
        }
        Text(item.count.toString(), modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
    }
}

private fun UiMenuBuilder.entityMenu(entity: Entity) {
    val minecraft = Minecraft.getInstance()
    val group = EditorWorldOps.selectedEntities().takeIf { entity in it } ?: listOf(entity)
    val many = group.size > 1
    val suffix = if (many) " (${group.size})" else ""
    item("Фокус", shortcut = "F") { EditorCamera.focus(entity) }
    if (!many) item("Переименовать", shortcut = "F2") { OutlinerState.renamingId = entity.id }
    if (!many && entity is com.dimalab.storymodengine.common.entity.npc.NpcEntity) {
        separator()
        item("Открыть в NPC-редакторе", image = "npc") {
            com.dimalab.storymodengine.client.editor.assetedit.docs.NpcInstanceDocument.open(entity)
        }
        val template = entity.templateId()
        item("Открыть шаблон", image = "npc", enabled = template != null) {
            template?.let {
                com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments.openEditor(
                    com.dimalab.storymodengine.client.editor.assetedit.docs.NpcTemplateDocument.entry(it),
                )
            }
        }
    }
    separator()
    item("Копировать$suffix", shortcut = "Ctrl+C") { EditorClipboard.copy(group) }
    item("Вырезать$suffix", shortcut = "Ctrl+X") { EditorClipboard.cut(group) }
    item("Вставить", shortcut = "Ctrl+V", enabled = EditorClipboard.canPaste) { EditorClipboard.paste() }
    item("Дублировать$suffix", shortcut = "Ctrl+D") { EditorWorldOps.duplicate(group) }
    item("Удалить$suffix", shortcut = "Del") { EditorWorldOps.delete(group) }
    separator()
    submenu("Трансформация") {
        item("Копировать трансформацию", shortcut = "Ctrl+Shift+C") { EditorClipboard.copyTransform(entity) }
        item("Вставить трансформацию", shortcut = "Ctrl+Shift+V", enabled = EditorClipboard.transform != null) { EditorClipboard.pasteTransform(TransformPart.ALL, group) }
        item("Вставить позицию", enabled = EditorClipboard.transform != null) { EditorClipboard.pasteTransform(TransformPart.POSITION, group) }
        item("Вставить поворот", enabled = EditorClipboard.transform != null) { EditorClipboard.pasteTransform(TransformPart.ROTATION, group) }
        item("Вставить масштаб", enabled = EditorClipboard.transform != null) { EditorClipboard.pasteTransform(TransformPart.SCALE, group) }
        separator()
        item("Опустить на землю", shortcut = "End") { EditorAlign.dropToGround(group) }
        item("Сбросить поворот") { EditorClipboard.resetRotation(group) }
        item("Сбросить масштаб") { EditorClipboard.resetScale(group) }
    }
    submenu("В папку") {
        val ids = group.map { it.id }
        for (folder in EditorSceneState.folderNames()) {
            radio(folder, EditorSceneState.folderOf(entity) == folder) { moveToFolder(ids, folder) }
        }
        if (EditorSceneState.folderNames().isNotEmpty()) separator()
        item("Новая папка") {
            EditorSceneState.record("Новая папка") {
                val folder = EditorSceneState.createFolder()
                moveToFolder(ids, folder)
                OutlinerState.renamingFolder = folder
            }
        }
        item("Без папки", enabled = group.any { EditorSceneState.folderOf(it) != null }) { moveToFolder(ids, null) }
    }
    check("Скрыть во вьюпорте$suffix", EditorSceneState.isHidden(entity)) { value ->
        EditorSceneState.setHiddenAll(group, value, if (value) "Скрыть$suffix" else "Показать$suffix")
    }
    check("Заблокировать$suffix", EditorSceneState.isLocked(entity)) { value ->
        EditorSceneState.record(if (value) "Заблокировать$suffix" else "Разблокировать$suffix") { group.forEach { EditorSceneState.setLocked(it, value) } }
    }
    item("Сохранить как префаб…") { Prefabs.saveDialogOpen = true }
    separator()
    item("Копировать UUID") { minecraft.keyboardHandler.clipboard = entity.uuid.toString() }
    if (entity is SmeActorEntity) {
        item("Копировать имя") { minecraft.keyboardHandler.clipboard = entity.actorName() }
    }
    item("Телепортироваться сюда") {
        minecraft.player?.connection?.sendCommand(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", entity.x, entity.y, entity.z))
    }
}

@Composable
private fun EntityRow(
    item: OutlinerItem.EntityItem,
    onSelect: (com.dimalab.storymodengine.client.ui.UiEvent, Int) -> Unit,
    onMenu: (com.dimalab.storymodengine.client.ui.UiEvent, UiMenuBuilder.() -> Unit) -> Boolean,
) {
    val colors = LocalUiTheme.current.colors
    val row = item.row
    val selected = EditorSelection.isSelected(row.id)
    val primary = EditorSelection.isPrimary(row.id)
    val renaming = OutlinerState.renamingId == row.id
    var buffer by remember(row.id, renaming) { mutableStateOf(row.name) }
    val muted = row.hidden
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(4f + item.depth * 10f, 2f, 4f, 2f)
            .gap(4f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .background(if (primary) withAlpha(colors.accent, 0x70) else if (selected) withAlpha(colors.accent, 0x38) else 0)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(if (selected) withAlpha(colors.accent, 0x80) else colors.surfaceHover) }
            .onClick { event ->
                onSelect(event, row.id)
                if (event.clickCount >= 2) entityOf(row.id)?.let { EditorCamera.focus(it) }
            }
            .onContextMenu { event ->
                val entity = entityOf(row.id) ?: return@onContextMenu false
                if (!EditorSelection.isSelected(row.id)) EditorSelection.entityId = row.id
                onMenu(event) { entityMenu(entity) }
            }
            .dragSource { start ->
                if (start.button != 0 || renaming) return@dragSource null
                val ids = if (EditorSelection.isSelected(row.id)) EditorSelection.ids else listOf(row.id)
                UiDragOffer(OutlinerDrag(ids)) {
                    Row(modifier = Modifier.padding(5f, 3f).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER).borderRadius(3f).background(0xE0202630.toInt()).border(1f, row.group.color, 3f)) {
                        Icon(row.group.icon, 10f, row.group.color)
                        Text(if (ids.size > 1) "${row.name} +${ids.size - 1}" else row.name, modifier = Modifier.textWrap(false))
                    }
                }
            },
    ) {
        ToggleIcon(if (row.hidden) "eye_off" else "eye", row.hidden, if (row.hidden) "Показать" else "Скрыть во вьюпорте") {
            entityOf(row.id)?.let { EditorSceneState.setHidden(it, !row.hidden) }
        }
        ToggleIcon(if (row.locked) "lock" else "unlock", row.locked, if (row.locked) "Разблокировать" else "Заблокировать") {
            entityOf(row.id)?.let { EditorSceneState.setLocked(it, !row.locked) }
        }
        Icon(row.group.icon, 10f, if (muted) colors.textMuted else row.group.color)
        if (renaming) {
            fun commit() {
                entityOf(row.id)?.let { if (buffer.isNotBlank() && buffer != row.name) EditorWorldOps.rename(it, buffer) }
                OutlinerState.renamingId = null
            }
            TextField(
                buffer, { buffer = it },
                onSubmit = { commit() },
                onFocusChange = { focused -> if (!focused && OutlinerState.renamingId == row.id) commit() },
                modifier = Modifier.grow(1f).width(UiLength.Auto).autoFocus(),
            )
        } else {
            Text(
                row.name,
                modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS)
                    .foreground(if (muted) colors.textMuted else colors.text),
            )
        }
        Text(
            row.type,
            modifier = Modifier.width(UiLength.Px(TYPE_COLUMN)).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS)
                .textStyle(UiTextRole.CAPTION, colors.textMuted),
        )
    }
}

@Composable
private fun ToggleIcon(icon: String, active: Boolean, tooltip: String, onToggle: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Tooltip(tooltip, delayMillis = 500L, alignment = UiPopupAlignment.BELOW_END) {
        Box(
            modifier = Modifier
                .size(UiLength.Px(TOGGLE_COLUMN), UiLength.Px(TOGGLE_COLUMN))
                .centerItems()
                .borderRadius(UiRadius.SM)
                .cursor(UiCursorShape.POINTER)
                .hovered { background(colors.surfaceHover) }
                .onClick { onToggle() },
        ) {
            Icon(icon, 9f, if (active) 0xFFF0B84A.toInt() else withAlpha(colors.textMuted, 0x70))
        }
    }
}

private const val TOGGLE_COLUMN = 13f
private const val TYPE_COLUMN = 74f
private const val SCAN_RADIUS = 128f
private const val MAX_GROUP_ROWS = 300

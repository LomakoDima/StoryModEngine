package com.dimalab.storymodengine.client.editor.viewport

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assets.SpinningModel
import com.dimalab.storymodengine.client.entity.ClientNpcTemplates
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Grid
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.IconButton
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiDragOffer
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiRadius
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.elevation
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.clip
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.dragSource
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.height
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onHoverChange
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.position
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.common.actor.ActorKind
import com.dimalab.storymodengine.common.editor.EditorSpawnActorPacket

class PlaceDrag(val item: PlaceItem)

private class PlaceCategory(val id: String, val title: String, val icon: String, val color: Int)

private val CATEGORIES: List<PlaceCategory> = listOf(
    PlaceCategory(EditorSpawnActorPacket.NPC, "NPC", "npc", 0xFFE8A3C8.toInt()),
    PlaceCategory(EditorSpawnActorPacket.MODEL, "Модель", "model", 0xFF6BD68A.toInt()),
    PlaceCategory(com.dimalab.storymodengine.client.editor.prefab.Prefabs.CATEGORY, "Префабы", "objects", com.dimalab.storymodengine.client.editor.prefab.Prefabs.COLOR),
    PlaceCategory(com.dimalab.storymodengine.client.editor.assets.WorldContent.CATEGORY, "Постройки", "home", 0xFFE0B35A.toInt()),
) + ActorKind.values().map { PlaceCategory(it.id(), it.title(), it.icon(), it.color()) }

object PlaceActorsPopup {
    var open by mutableStateOf(false)
    var anchor by mutableStateOf(com.dimalab.storymodengine.client.ui.UiRect(0f, 0f, 0f, 0f))

    fun toggle() {
        open = !open
    }

    fun close() {
        open = false
    }
}

private object PlaceActorsState {
    var category by mutableStateOf(EditorSpawnActorPacket.MODEL)
    var compact by mutableStateOf(false)
    val recent = mutableStateListOf<PlaceItem>()

    fun remember(item: PlaceItem) {
        recent.removeIf { it.category == item.category && it.preset == item.preset }
        recent.add(0, item)
        while (recent.size > RECENT_LIMIT) recent.removeAt(recent.size - 1)
    }
}

private val PRESET_TITLES = mapOf(
    "cave" to "Пещера", "fire" to "Огонь", "campfire" to "Костёр", "water" to "Вода", "portal" to "Портал", "rain" to "Дождь",
    "flame" to "Пламя", "smoke" to "Дым", "campfire_cosy_smoke" to "Дым костра", "end_rod" to "Искры", "happy_villager" to "Зелёные искры",
    "dripping_water" to "Капли", "soul_fire_flame" to "Пламя душ", "enchant" to "Руны", "snowflake" to "Снег",
)

private fun itemsFor(category: String): List<PlaceItem> {
    val color = CATEGORIES.firstOrNull { it.id == category }?.color ?: 0xFFFFFFFF.toInt()
    return when (category) {
        EditorSpawnActorPacket.NPC -> listOf(PlaceItem(category, "", "Пустой NPC", "npc", color, "player_model")) +
            ClientNpcTemplates.all().sortedBy { it.name() }.map { template ->
                PlaceItem(category, template.name(), template.displayName().ifEmpty { template.name() }, "npc", color, template.name())
            }
        EditorSpawnActorPacket.MODEL -> ModelPreviews.names().map { PlaceItem.model(it) }
        com.dimalab.storymodengine.client.editor.prefab.Prefabs.CATEGORY -> com.dimalab.storymodengine.client.editor.prefab.Prefabs.all().map { com.dimalab.storymodengine.client.editor.prefab.Prefabs.placeItem(it) }
        ActorKind.VFX.id() -> VfxEffects.placeItems()
        com.dimalab.storymodengine.client.editor.assets.WorldContent.CATEGORY -> structureItems()
        else -> {
            val kind = ActorKind.byId(category) ?: return emptyList()
            kind.presets().keys.map { preset ->
                val title = when {
                    kind == ActorKind.LIGHT -> "${kind.title()} $preset"
                    preset == "default" -> kind.title()
                    else -> PRESET_TITLES[preset] ?: preset
                }
                PlaceItem(kind.id(), preset, title, kind.icon(), kind.color())
            }
        }
    }
}

private fun structureItems(): List<PlaceItem> {
    val entries = com.dimalab.storymodengine.client.editor.assets.AssetIndex.snapshot?.all ?: return emptyList()
    val order = listOf(
        com.dimalab.storymodengine.client.editor.assets.AssetKind.STRUCTURE,
        com.dimalab.storymodengine.client.editor.assets.AssetKind.WORLD_STRUCTURE,
        com.dimalab.storymodengine.client.editor.assets.AssetKind.FEATURE,
    )
    return entries
        .filter { it.kind in order && !com.dimalab.storymodengine.client.editor.assets.WorldContent.hiddenStructure(it) }
        .sortedWith(compareBy({ order.indexOf(it.kind) }, { it.id.toString() }))
        .mapNotNull { com.dimalab.storymodengine.client.editor.assets.WorldContent.placeItem(it) }
}

@Composable
fun PlaceActorsPanel() {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    var query by remember { mutableStateOf("") }
    val category = PlaceActorsState.category
    val trimmed = query.trim()
    val all = itemsFor(category)
    val items = all.filter { trimmed.isEmpty() || it.title.contains(trimmed, ignoreCase = true) || it.preset.contains(trimmed, ignoreCase = true) }
    Column(
        modifier = Modifier
            .size(UiLength.Px(PANEL_WIDTH), UiLength.Px(PANEL_HEIGHT))
            .gap(0f)
            .clip()
            .borderRadius(UiRadius.MD)
            .background(withAlpha(colors.surface, 0xFA))
            .border(1f, colors.border, UiRadius.MD)
            .then(theme.elevation(3)),
    ) {
        Row(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .padding(UiSpacing.XS, UiSpacing.XS)
                .gap(UiSpacing.XS)
                .alignItems(UiAlign.START, UiAlign.CENTER),
        ) {
            Box(modifier = Modifier.grow(1f)) {
                TextField(
                    query,
                    { query = it },
                    placeholder = "Поиск по каталогу…",
                    modifier = Modifier.width(UiLength.Percent(100f)),
                )
            }
            IconButton(
                if (PlaceActorsState.compact) "grid_view" else "list_view",
                { PlaceActorsState.compact = !PlaceActorsState.compact },
                tooltip = if (PlaceActorsState.compact) "Плитками" else "Списком",
                size = BUTTON_SIZE,
            )
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).gap(0f)) {
            Column(
                modifier = Modifier
                    .size(UiLength.Px(CATEGORY_WIDTH), UiLength.Percent(100f))
                    .padding(UiSpacing.XXS, 0f)
                    .gap(1f)
                    .background(withAlpha(0xFF000000.toInt(), 0x28))
                    .scrollable(),
            ) {
                for (entry in CATEGORIES) {
                    CategoryRow(entry, entry.id == category, itemsFor(entry.id).size)
                }
            }
            Box(modifier = Modifier.size(UiLength.Px(1f), UiLength.Percent(100f)).background(withAlpha(colors.border, 0x70)))
            Column(
                modifier = Modifier
                    .grow(1f)
                    .height(UiLength.Percent(100f))
                    .padding(UiSpacing.XS)
                    .gap(UiSpacing.XS)
                    .scrollable(),
            ) {
                if (trimmed.isEmpty() && PlaceActorsState.recent.isNotEmpty()) {
                    SectionLabel("Недавние")
                    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XXS)) {
                        for (item in PlaceActorsState.recent.toList()) {
                            RecentChip(item)
                        }
                    }
                }
                SectionLabel(if (trimmed.isEmpty()) categoryTitle(category) else "Найдено: ${items.size}")
                if (category == com.dimalab.storymodengine.client.editor.assets.WorldContent.CATEGORY) {
                    com.dimalab.storymodengine.client.ui.Checkbox(
                        com.dimalab.storymodengine.client.editor.assets.WorldContent.wholeStructuresOnly,
                        { value -> com.dimalab.storymodengine.client.editor.assets.WorldContent.wholeStructuresOnly = value },
                        label = "Без вспомогательных частей (улицы, стены, куски)",
                    )
                }
                if (items.isEmpty()) {
                    Text(
                        if (category == EditorSpawnActorPacket.MODEL && trimmed.isEmpty()) {
                            "Нет моделей. Импортируйте GLB через «Контент»."
                        } else {
                            "Ничего не найдено"
                        },
                        modifier = Modifier.width(UiLength.Percent(100f)).padding(UiSpacing.XS).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
                    )
                }
                if (PlaceActorsState.compact) {
                    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(1f)) {
                        for (item in items) {
                            PlaceRow(item)
                        }
                    }
                } else {
                    Grid(columns = 3, modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS)) {
                        for (item in items) {
                            PlaceTile(item)
                        }
                    }
                }
            }
        }
        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Px(1f)).background(withAlpha(colors.border, 0x90)))
        Row(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .padding(UiSpacing.SM, UiSpacing.XXS)
                .gap(UiSpacing.XS)
                .alignItems(UiAlign.START, UiAlign.CENTER),
        ) {
            val active = PropPlacement.item
            if (active == null) {
                Text(
                    "Перетащите во вьюпорт или кликните и поставьте ЛКМ",
                    modifier = Modifier.grow(1f).textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
                )
            } else {
                Icon(active.icon, theme.metrics.iconSmall, active.color)
                Text(active.title, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION))
                Box(modifier = Modifier.grow(1f))
                Text("ЛКМ — поставить · Esc — отмена", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val colors = LocalUiTheme.current.colors
    Text(
        text.uppercase(),
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .textWrap(false)
            .textStyle(UiTextRole.CAPTION)
            .foreground(withAlpha(colors.textMuted, 0xC0))
            .textOverflow(UiTextOverflow.ELLIPSIS),
    )
}

@Composable
private fun CategoryRow(entry: PlaceCategory, active: Boolean, count: Int) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(UiSpacing.XXS, UiSpacing.XXS)
            .gap(UiSpacing.XS)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .borderRadius(UiRadius.SM)
            .background(if (active) withAlpha(entry.color, 0x28) else 0)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(if (active) withAlpha(entry.color, 0x38) else colors.surfaceHover) }
            .onClick { PlaceActorsState.category = entry.id },
    ) {
        Box(
            modifier = Modifier
                .size(UiLength.Px(2f), UiLength.Px(theme.metrics.rowHeight - 6f))
                .borderRadius(1f)
                .background(if (active) entry.color else 0),
        )
        Icon(entry.icon, theme.metrics.iconSmall, if (active) entry.color else colors.textMuted)
        Text(
            entry.title,
            modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS).foreground(if (active) colors.text else colors.textMuted),
        )
        if (count > 0) {
            Text(
                count.toString(),
                modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textDisabled),
            )
        }
    }
}

@Composable
private fun RecentChip(item: PlaceItem) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Row(
        modifier = Modifier
            .padding(UiSpacing.XS, UiSpacing.XXS)
            .gap(UiSpacing.XXS)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .borderRadius(UiRadius.PILL)
            .background(withAlpha(0xFF000000.toInt(), 0x40))
            .border(1f, withAlpha(item.color, 0x50), UiRadius.PILL)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(colors.surfaceHover) }
            .onClick { pick(item) },
    ) {
        Icon(item.icon, theme.metrics.iconSmall - 1f, item.color)
        Text(item.title, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION))
    }
}

@Composable
private fun PlaceRow(item: PlaceItem) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val active = PropPlacement.item == item
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(UiSpacing.XS, UiSpacing.XXS)
            .gap(UiSpacing.XS)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .borderRadius(UiRadius.SM)
            .background(if (active) withAlpha(colors.accent, 0x50) else 0)
            .cursor(UiCursorShape.GRAB)
            .hovered { background(if (active) withAlpha(colors.accent, 0x70) else colors.surfaceHover) }
            .onClick { pick(item) }
            .then(dragModifier(item)),
    ) {
        Icon(item.icon, theme.metrics.iconSmall, item.color)
        Text(item.title, modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS))
        if (item.subtitle.isNotEmpty() && item.subtitle != item.title) {
            Text(item.subtitle, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textDisabled))
        }
    }
}

@Composable
private fun PlaceTile(item: PlaceItem) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    var hovered by remember { mutableStateOf(false) }
    val active = PropPlacement.item == item
    Column(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(UiSpacing.XXS)
            .gap(UiSpacing.XXS)
            .borderRadius(UiRadius.SM)
            .background(if (active) withAlpha(colors.accent, 0x40) else withAlpha(0xFF000000.toInt(), 0x30))
            .border(1f, if (active) colors.accent else withAlpha(colors.border, 0x60), UiRadius.SM)
            .cursor(UiCursorShape.GRAB)
            .hovered { background(if (active) withAlpha(colors.accent, 0x60) else colors.surfaceHover) }
            .onHoverChange { hovered = it }
            .onClick { pick(item) }
            .then(dragModifier(item)),
    ) {
        Box(
            modifier = Modifier
                .size(UiLength.Percent(100f), UiLength.Px(TILE_PREVIEW))
                .borderRadius(UiRadius.SM)
                .background(withAlpha(0xFF000000.toInt(), 0x50)),
        ) {
            if (item.isModel) {
                SpinningModel(item.preset, Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)), spinning = hovered)
            } else {
                Icon(item.icon, TILE_PREVIEW * 0.5f, item.color, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER))
            }
            if (active) {
                Icon("check", 8f, colors.accent, modifier = Modifier.align(UiAlign.END, UiAlign.START).padding(1f))
            }
        }
        Text(
            item.title,
            modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION)
                .textOverflow(if (hovered) UiTextOverflow.MARQUEE else UiTextOverflow.ELLIPSIS),
        )
    }
}

private fun pick(item: PlaceItem) {
    PlaceActorsState.remember(item)
    PropPlacement.beginItem(item)
    PlaceActorsPopup.close()
}

private fun dragModifier(item: PlaceItem): Modifier = Modifier.dragSource { start ->
    if (start.button != 0) return@dragSource null
    PlaceActorsState.remember(item)
    UiDragOffer(PlaceDrag(item)) {
        Row(
            modifier = Modifier
                .padding(UiSpacing.SM, UiSpacing.XXS)
                .gap(UiSpacing.XS)
                .alignItems(UiAlign.START, UiAlign.CENTER)
                .borderRadius(UiRadius.SM)
                .background(0xE0202630.toInt())
                .border(1f, item.color, UiRadius.SM),
        ) {
            Icon(item.icon, 10f, item.color)
            Text(item.title, modifier = Modifier.textWrap(false))
        }
    }
}

private fun categoryTitle(id: String): String = CATEGORIES.firstOrNull { it.id == id }?.title ?: "Каталог"

private const val PANEL_WIDTH = 348f
private const val PANEL_HEIGHT = 296f
private const val CATEGORY_WIDTH = 104f
private const val TILE_PREVIEW = 42f
private const val BUTTON_SIZE = 16f
private const val RECENT_LIMIT = 6

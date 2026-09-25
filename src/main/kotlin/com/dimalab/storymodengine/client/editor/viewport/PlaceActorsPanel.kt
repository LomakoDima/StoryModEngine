package com.dimalab.storymodengine.client.editor.viewport

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiDragOffer
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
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
) + ActorKind.values().map { PlaceCategory(it.id(), it.title(), it.icon(), it.color()) }

private object PlaceActorsState {
    var category by mutableStateOf(EditorSpawnActorPacket.MODEL)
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

@Composable
fun PlaceActorsPanel() {
    val colors = LocalUiTheme.current.colors
    var query by remember { mutableStateOf("") }
    val category = PlaceActorsState.category
    val items = itemsFor(category).filter { query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) || it.preset.contains(query.trim(), ignoreCase = true) }
    Column(
        modifier = Modifier
            .position(6f, 30f)
            .size(UiLength.Px(PANEL_WIDTH), UiLength.Px(PANEL_HEIGHT))
            .padding(5f)
            .gap(4f)
            .borderRadius(5f)
            .background(withAlpha(colors.surface, 0xF4))
            .border(1f, colors.border, 5f),
    ) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Icon("add_prop", 11f)
            Text("Разместить", modifier = Modifier.textWrap(false).fontStyle(bold = true))
            Box(modifier = Modifier.grow(1f))
            TextField(query, { query = it }, placeholder = "Поиск…", modifier = Modifier.width(UiLength.Px(110f)))
            Box(
                modifier = Modifier
                    .padding(3f)
                    .borderRadius(3f)
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(colors.surfaceHover) }
                    .onClick { EditorViewport.pickerOpen = false },
            ) {
                Icon("close", 9f, colors.textMuted)
            }
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).gap(4f)) {
            Column(
                modifier = Modifier
                    .size(UiLength.Px(CATEGORY_WIDTH), UiLength.Percent(100f))
                    .gap(1f)
                    .padding(2f)
                    .borderRadius(3f)
                    .background(withAlpha(0xFF000000.toInt(), 0x30))
                    .scrollable(),
            ) {
                for (entry in CATEGORIES) {
                    val active = entry.id == category
                    Row(
                        modifier = Modifier
                            .width(UiLength.Percent(100f))
                            .padding(4f, 3f)
                            .gap(5f)
                            .alignItems(UiAlign.START, UiAlign.CENTER)
                            .borderRadius(3f)
                            .background(if (active) withAlpha(colors.accent, 0x70) else 0)
                            .cursor(UiCursorShape.POINTER)
                            .hovered { background(if (active) withAlpha(colors.accent, 0x90) else colors.surfaceHover) }
                            .onClick { PlaceActorsState.category = entry.id },
                    ) {
                        Icon(entry.icon, 10f, entry.color)
                        Text(entry.title, modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS))
                    }
                }
            }
            Column(modifier = Modifier.grow(1f).height(UiLength.Percent(100f)).gap(3f).scrollable()) {
                if (items.isEmpty()) {
                    Text(
                        if (category == EditorSpawnActorPacket.MODEL && query.isBlank()) "Нет моделей. Импортируйте GLB в «Контент»." else "Ничего не найдено",
                        modifier = Modifier.padding(4f).foreground(colors.textMuted),
                    )
                }
                Grid(columns = 3, modifier = Modifier.width(UiLength.Percent(100f)).gap(4f)) {
                    for (item in items) {
                        PlaceTile(item)
                    }
                }
            }
        }
        Text(
            "Перетащите во вьюпорт или кликните и поставьте ЛКМ",
            modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
        )
    }
}

@Composable
private fun PlaceTile(item: PlaceItem) {
    val colors = LocalUiTheme.current.colors
    var hovered by remember { mutableStateOf(false) }
    val active = PropPlacement.item == item
    Column(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(3f)
            .gap(2f)
            .borderRadius(4f)
            .background(if (active) withAlpha(colors.accent, 0x70) else withAlpha(0xFF000000.toInt(), 0x30))
            .cursor(UiCursorShape.GRAB)
            .hovered { background(if (active) withAlpha(colors.accent, 0x90) else colors.surfaceHover) }
            .onHoverChange { hovered = it }
            .onClick { PropPlacement.beginItem(item) }
            .dragSource { start ->
                if (start.button != 0) return@dragSource null
                UiDragOffer(PlaceDrag(item)) {
                    Row(
                        modifier = Modifier
                            .padding(5f, 3f)
                            .gap(4f)
                            .alignItems(UiAlign.START, UiAlign.CENTER)
                            .borderRadius(3f)
                            .background(0xE0202630.toInt())
                            .border(1f, item.color, 3f),
                    ) {
                        Icon(item.icon, 10f, item.color)
                        Text(item.title, modifier = Modifier.textWrap(false))
                    }
                }
            },
    ) {
        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Px(TILE_PREVIEW)).borderRadius(3f).background(withAlpha(0xFF000000.toInt(), 0x40))) {
            if (item.isModel) {
                SpinningModel(item.preset, Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)), spinning = hovered)
            } else {
                Icon(item.icon, TILE_PREVIEW * 0.55f, item.color, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER))
            }
        }
        Text(item.title, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).textOverflow(if (hovered) UiTextOverflow.MARQUEE else UiTextOverflow.ELLIPSIS))
        if (item.subtitle.isNotEmpty() && item.subtitle != item.title) {
            Text(item.subtitle, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).textOverflow(UiTextOverflow.ELLIPSIS).foreground(colors.textMuted))
        }
    }
}

private const val PANEL_WIDTH = 300f
private const val PANEL_HEIGHT = 230f
private const val CATEGORY_WIDTH = 86f
private const val TILE_PREVIEW = 34f

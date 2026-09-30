package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.docs.RecipeDocument
import com.dimalab.storymodengine.client.editor.assetedit.recipe.ItemDrag
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeChoice
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeIngredient
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeSlotRole
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeSlotSpot
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeStationSkin
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeType
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeWorkspace
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Canvas
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.Item
import com.dimalab.storymodengine.client.ui.LazyColumn
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiBoxMode
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.dropTarget
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onPlaced
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.position
import com.dimalab.storymodengine.client.ui.rememberLazyListState
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

private const val BOARD_PAD = UiSpacing.MD
private const val BOARD_SCROLLBAR = 8f
private const val CARD_GAP = UiSpacing.MD
private const val CARD_PAD = UiSpacing.XS

@Composable
fun RecipeBoard(document: RecipeDocument) {
    val colors = LocalUiTheme.current.colors
    val entries = RecipeWorkspace.entries
    if (entries.isEmpty()) {
        Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(BOARD_PAD)) {
            Text(
                "Нет открытых рецептов — добавьте карточку кнопкой на панели инструментов",
                modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
        return
    }
    var available by remember { mutableStateOf(0f) }
    val scale = RecipeWorkspace.scale
    val cardWidth = RecipeStationSkin.WINDOW_WIDTH * scale + CARD_PAD * 2f
    val columns = max(1, floor((available + CARD_GAP) / (cardWidth + CARD_GAP)).toInt())
    val rows = entries.chunked(columns)
    val state = rememberLazyListState()
    val selected = RecipeWorkspace.selected
    var revealed by remember { mutableStateOf<String?>(null) }
    if (selected != revealed) {
        revealed = selected
        val index = entries.indexOfFirst { it.key == selected }
        if (index >= 0) state.scrollToIndex(index / columns)
    }
    LazyColumn(
        state = state,
        gap = CARD_GAP,
        overscan = 1,
        modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))
            .padding(BOARD_PAD, BOARD_PAD, BOARD_PAD + BOARD_SCROLLBAR, BOARD_PAD)
            .onPlaced { rect ->
                val content = rect.width - BOARD_PAD * 2f - BOARD_SCROLLBAR
                if (abs(content - available) > 0.5f) available = content
            },
    ) {
        items(rows.size, key = { index -> rows[index].first().key }) { index ->
            Row(modifier = Modifier.gap(CARD_GAP)) {
                for (entry in rows[index]) {
                    val card = RecipeWorkspace.document(entry.key) ?: continue
                    RecipeCard(card, entry.key, entry.key == selected, cardWidth)
                }
            }
        }
    }
}

@Composable
private fun RecipeCard(document: RecipeDocument, key: String, selected: Boolean, cardWidth: Float) {
    document.revision
    val colors = LocalUiTheme.current.colors
    val type = RecipeType.of(document.spec.rawType)
    val scale = RecipeWorkspace.scale
    Column(
        modifier = Modifier
            .width(UiLength.Px(cardWidth))
            .gap(UiSpacing.XS)
            .padding(CARD_PAD)
            .background(if (selected) withAlpha(colors.accent, 0x28) else colors.surface)
            .border(1f, if (selected) colors.accent else colors.border, 4f)
            .cursor(UiCursorShape.POINTER)
            .onClick { RecipeWorkspace.select(key) },
    ) {
        Row(
            modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS).alignItems(UiAlign.START, UiAlign.CENTER),
        ) {
            Text(
                document.title,
                modifier = Modifier.grow(1f).textWrap(false).textStyle(UiTextRole.BODY_STRONG)
                    .textOverflow(UiTextOverflow.ELLIPSIS),
            )
            if (document.dirty) {
                Text("•", modifier = Modifier.textWrap(false).foreground(colors.accent))
            }
            Icon(
                "close", 8f, colors.textMuted,
                modifier = Modifier.cursor(UiCursorShape.POINTER).onClick { RecipeWorkspace.remove(key) },
            )
        }
        if (document.draft) {
            Text(
                "Черновик — файл и рецепт в игре появятся после сохранения",
                modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.warning),
            )
        }
        if (type == null) {
            Text(
                "Тип «${document.spec.rawType}» без визуального редактора",
                modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.warning),
            )
            return@Column
        }
        val skin = RecipeStationSkin.of(type)
        Station(document, skin, scale)
        if (skin.note.isNotEmpty()) {
            Text(skin.note, modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
        }
    }
}

@Composable
private fun Station(document: RecipeDocument, skin: RecipeStationSkin, scale: Float) {
    document.revision
    val width = skin.windowWidth * scale
    val top = RecipeStationSkin.CONTENT_HEIGHT * scale
    val edge = RecipeStationSkin.EDGE_HEIGHT * scale
    val height = top + edge
    val u1 = skin.windowWidth / RecipeStationSkin.SHEET
    val shapeless = if (document.spec.type == RecipeType.CRAFTING_SHAPELESS) document.spec.shapelessIngredients() else null
    Box(mode = UiBoxMode.FREE, modifier = Modifier.size(UiLength.Px(width), UiLength.Px(height))) {
        Canvas(modifier = Modifier.size(UiLength.Px(width), UiLength.Px(height))) {
            imageRegion(
                skin.texture, 0f, 0f, width, top,
                0f, 0f, u1, RecipeStationSkin.CONTENT_HEIGHT / RecipeStationSkin.SHEET,
            )
            imageRegion(
                skin.texture, 0f, top, width, edge,
                0f, RecipeStationSkin.EDGE_TOP / RecipeStationSkin.SHEET,
                u1, (RecipeStationSkin.EDGE_TOP + RecipeStationSkin.EDGE_HEIGHT) / RecipeStationSkin.SHEET,
            )
        }
        for (spot in skin.slots) {
            StationSlot(document, spot, scale, shapeless)
        }
    }
}

@Composable
private fun StationSlot(document: RecipeDocument, spot: RecipeSlotSpot, scale: Float, shapeless: List<RecipeIngredient>?) {
    document.revision
    val colors = LocalUiTheme.current.colors
    val size = RecipeStationSkin.SLOT_SIZE * scale
    val ingredient = ingredientOf(document, spot, shapeless)
    val label = when (spot.role) {
        RecipeSlotRole.RESULT -> document.spec.resultItem
        RecipeSlotRole.FUEL -> ""
        else -> ingredient.primary.item ?: ingredient.primary.tag?.let { "#$it" } ?: ""
    }
    val tag = spot.role != RecipeSlotRole.RESULT && !ingredient.primary.tag.isNullOrBlank()
    Box(
        modifier = Modifier
            .size(UiLength.Px(size), UiLength.Px(size))
            .position(spot.x * scale, spot.y * scale)
            .alignItems(UiAlign.CENTER, UiAlign.CENTER)
            .cursor(if (spot.role == RecipeSlotRole.FUEL) UiCursorShape.DEFAULT else UiCursorShape.POINTER)
            .hovered { background(withAlpha(colors.accent, 0x30)) }
            .dropTarget(
                accepts = { payload -> spot.role != RecipeSlotRole.FUEL && payload is ItemDrag },
                onDrop = { payload, event ->
                    val drag = payload as? ItemDrag ?: return@dropTarget false
                    put(document, spot, drag.id, event.isShift)
                    true
                },
            )
            .onClick { event ->
                if (spot.role == RecipeSlotRole.FUEL) return@onClick
                if (event.button == 1) clear(document, spot) else select(document, spot)
            },
    ) {
        when {
            spot.role == RecipeSlotRole.FUEL -> Icon("material", size * 0.5f, withAlpha(colors.textDisabled, 0x60))
            label.isBlank() -> Unit
            tag -> Icon("content", size * 0.6f, colors.accent)
            else -> Item(label, tooltip = true, decorations = false, modifier = Modifier.size(UiLength.Px(size), UiLength.Px(size)))
        }
    }
}

private fun ingredientOf(document: RecipeDocument, spot: RecipeSlotSpot, shapeless: List<RecipeIngredient>? = null): RecipeIngredient =
    when (spot.role) {
        RecipeSlotRole.GRID -> if (document.spec.type == RecipeType.CRAFTING_SHAPELESS) {
            (shapeless ?: document.spec.shapelessIngredients()).getOrElse(spot.index) { RecipeIngredient.EMPTY }
        } else {
            document.slot(spot.index)
        }
        RecipeSlotRole.INGREDIENT -> document.spec.single("ingredient")
        RecipeSlotRole.TEMPLATE -> document.spec.single("template")
        RecipeSlotRole.BASE -> document.spec.single("base")
        RecipeSlotRole.ADDITION -> document.spec.single("addition")
        else -> RecipeIngredient.EMPTY
    }

private fun put(document: RecipeDocument, spot: RecipeSlotSpot, id: String, alternative: Boolean) {
    if (spot.role == RecipeSlotRole.RESULT) {
        document.spec.resultItem = id
        document.edited()
        return
    }
    val current = ingredientOf(document, spot)
    val next = if (alternative && !current.isEmpty) current.plus(RecipeChoice.item(id)) else current.withPrimary(RecipeChoice.item(id))
    write(document, spot, next)
}

private fun clear(document: RecipeDocument, spot: RecipeSlotSpot) {
    if (spot.role == RecipeSlotRole.RESULT) {
        document.spec.resultItem = ""
        document.edited()
        return
    }
    write(document, spot, RecipeIngredient.EMPTY)
}

private fun select(document: RecipeDocument, spot: RecipeSlotSpot) {
    document.selectedSlot = if (spot.role == RecipeSlotRole.GRID) spot.index else -1
    document.selectedKey = when (spot.role) {
        RecipeSlotRole.INGREDIENT -> "ingredient"
        RecipeSlotRole.TEMPLATE -> "template"
        RecipeSlotRole.BASE -> "base"
        RecipeSlotRole.ADDITION -> "addition"
        RecipeSlotRole.RESULT -> "result"
        else -> ""
    }
    RecipeWorkspace.select(document.entry.key)
}

private fun write(document: RecipeDocument, spot: RecipeSlotSpot, ingredient: RecipeIngredient) {
    when (spot.role) {
        RecipeSlotRole.GRID -> if (document.spec.type == RecipeType.CRAFTING_SHAPELESS) {
            val list = ArrayList(document.spec.shapelessIngredients())
            while (list.size <= spot.index) list += RecipeIngredient.EMPTY
            list[spot.index] = ingredient
            document.spec.setShapelessIngredients(list.filter { !it.isEmpty })
            document.edited()
        } else {
            document.setSlot(spot.index, ingredient)
        }
        RecipeSlotRole.INGREDIENT -> {
            document.spec.setSingle("ingredient", ingredient)
            document.edited()
        }
        RecipeSlotRole.TEMPLATE -> {
            document.spec.setSingle("template", ingredient)
            document.edited()
        }
        RecipeSlotRole.BASE -> {
            document.spec.setSingle("base", ingredient)
            document.edited()
        }
        RecipeSlotRole.ADDITION -> {
            document.spec.setSingle("addition", ingredient)
            document.edited()
        }
        else -> Unit
    }
}

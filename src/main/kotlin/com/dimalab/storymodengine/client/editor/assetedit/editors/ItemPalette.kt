package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.recipe.ItemDrag
import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.client.editor.assets.AssetKind
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Item
import com.dimalab.storymodengine.client.ui.LazyColumn
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiDragOffer
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.dragSource
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.width

@Composable
fun ItemPalette(onPick: (String) -> Unit) {
    val colors = LocalUiTheme.current.colors
    var query by remember { mutableStateOf("") }
    val snapshot = AssetIndex.snapshot
    val entries = remember(query, snapshot) {
        val needle = query.trim().lowercase()
        (snapshot?.all ?: emptyList())
            .asSequence()
            .filter { it.kind == AssetKind.ITEM || it.kind == AssetKind.BLOCK }
            .filter { needle.isEmpty() || it.id.toString().contains(needle) || itemDisplayName(it.id.toString()).lowercase().contains(needle) }
            .toList()
    }
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(UiSpacing.XS)) {
        TextField(
            query,
            { query = it },
            placeholder = "Поиск предмета",
            modifier = Modifier.width(UiLength.Percent(100f)).padding(UiSpacing.XS, UiSpacing.XS),
        )
        if (entries.isEmpty()) {
            Text("Ничего не найдено", modifier = Modifier.padding(UiSpacing.SM).textStyle(UiTextRole.CAPTION, colors.textMuted))
        } else {
            LazyColumn(gap = 1f, modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
                items(entries.size, key = { index -> entries[index].id.toString() }) { index ->
                    ItemPaletteRow(entries[index].id.toString(), entries[index].id.path, onPick)
                }
            }
        }
    }
}

@Composable
private fun ItemPaletteRow(id: String, name: String, onPick: (String) -> Unit) {
    val colors = LocalUiTheme.current.colors
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(UiSpacing.XS, 1f)
            .gap(UiSpacing.XS)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(colors.surfaceHover) }
            .dragSource { start ->
                if (start.button != 0) return@dragSource null
                UiDragOffer(ItemDrag(id)) {
                    Box(modifier = Modifier.padding(3f).borderRadius(3f).background(0xE0202630.toInt())) {
                        Item(id, tooltip = false, decorations = false)
                    }
                }
            }
            .onClick { onPick(id) },
    ) {
        Item(id, tooltip = true, decorations = false)
        Text(
            name,
            modifier = Modifier.grow(1f).textStyle(UiTextRole.CAPTION).textOverflow(UiTextOverflow.ELLIPSIS),
        )
    }
}

private val displayNames = HashMap<String, String>()

fun itemDisplayName(id: String): String = displayNames.getOrPut(id) {
    val location = net.minecraft.resources.ResourceLocation.tryParse(id) ?: return@getOrPut id
    val item = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(location) ?: return@getOrPut id
    item.getDescription().string
}

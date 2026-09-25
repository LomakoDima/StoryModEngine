package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.AssetEditorParts
import com.dimalab.storymodengine.client.editor.assetedit.BigToolButton
import com.dimalab.storymodengine.client.editor.assetedit.DetailsSection
import com.dimalab.storymodengine.client.editor.assetedit.EmptyHint
import com.dimalab.storymodengine.client.editor.assetedit.HeaderLabel
import com.dimalab.storymodengine.client.editor.assetedit.docs.ItemBlockDocument
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Item
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.SegmentedControl
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.fontFamily
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import net.minecraft.client.Minecraft

private val BACKGROUNDS = intArrayOf(0xFF1A1D22.toInt(), 0xFFC6C6C6.toInt(), 0xFF5D8A3A.toInt(), 0xFF3B2A1C.toInt())

@Composable
fun rememberItemBlockParts(document: ItemBlockDocument): AssetEditorParts {
    val revision = document.revision
    val stack = remember(document, revision) { document.stack() }
    if (stack.isEmpty) return AssetEditorParts(viewport = { EmptyHint("Предмет не найден в реестре") })
    val tooltip = remember(document, revision) { document.tooltip() }
    val states = remember(document, revision) { document.blockStates() }
    val tags = remember(document, revision) { document.tags() }
    val tabs = remember(document, revision) { document.creativeTabs() }
    var background by remember(document) { mutableStateOf(0) }
    val colors = LocalUiTheme.current.colors
    return AssetEditorParts(
        actions = {
            BigToolButton("item", "/give", "Выдать себе стак") {
                Minecraft.getInstance().player?.connection?.sendCommand("give @s ${document.entry.id} ${stack.maxStackSize}")
            }
        },
        header = {
            SegmentedControl(listOf("Тёмный", "Светлый", "Трава", "Земля"), background, { background = it }, segmentWidth = 50f)
            Box(modifier = Modifier.grow(1f))
            HeaderLabel(stack.hoverName.string)
        },
        viewport = {
            Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).background(BACKGROUNDS[background])) {
                Column(modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).gap(14f).alignItems(UiAlign.CENTER, UiAlign.START)) {
                    Item(stack, tooltip = true, decorations = false, modifier = Modifier.size(UiLength.Px(128f), UiLength.Px(128f)))
                    Row(modifier = Modifier.gap(10f).alignItems(UiAlign.START, UiAlign.END)) {
                        for (size in listOf(16f, 32f, 48f)) {
                            Box(modifier = Modifier.size(UiLength.Px(size + 6f), UiLength.Px(size + 6f)).borderRadius(3f).background(withAlpha(0xFF000000.toInt(), 0x50)).border(1f, withAlpha(colors.border, 0x60), 3f)) {
                                Item(stack, tooltip = false, decorations = false, modifier = Modifier.size(UiLength.Px(size), UiLength.Px(size)).align(UiAlign.CENTER, UiAlign.CENTER))
                            }
                        }
                    }
                }
            }
        },
        details = {
            DetailsSection("Подсказка") {
                Column(modifier = Modifier.width(UiLength.Percent(100f)).padding(5f).gap(1f).borderRadius(3f).background(0xF0100010.toInt()).border(1f, 0xFF28007F.toInt(), 3f)) {
                    tooltip.forEachIndexed { index, line ->
                        Text(line, modifier = Modifier.width(UiLength.Percent(100f)).fontFamily("minecraft:default").foreground(if (index == 0) 0xFFFFFFFF.toInt() else 0xFFA8A8A8.toInt()))
                    }
                }
            }
            if (states.isNotEmpty()) {
                DetailsSection("Состояния блока") {
                    for ((current, values) in states) {
                        Text(current, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.BODY).fontFamily("minecraft:default"))
                        Text(values, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
                    }
                }
            }
            if (tabs.isNotEmpty()) {
                DetailsSection("Вкладки творческого режима") {
                    Text(tabs.joinToString(" · "), modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.BODY))
                }
            }
            DetailsSection("Теги (${tags.size})") {
                if (tags.isEmpty()) Text("нет", modifier = Modifier.textStyle(UiTextRole.BODY).foreground(colors.textMuted))
                for (tag in tags) Text(tag, modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY).fontFamily("minecraft:default").foreground(0xFF8FB8FF.toInt()))
            }
        },
    )
}

package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.mojang.blaze3d.platform.InputConstants
import kotlinx.coroutines.isActive
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraftforge.client.settings.KeyModifier

object UiKeyNames {

    fun find(name: String): KeyMapping? = Minecraft.getInstance().options.keyMappings.firstOrNull { it.name == name }

    fun shortName(mapping: KeyMapping?): String? {
        if (mapping == null || mapping.isUnbound) return null
        val key = mapping.key
        val prefix = when (mapping.keyModifier) {
            KeyModifier.CONTROL -> "Ctrl+"
            KeyModifier.SHIFT -> "Shift+"
            KeyModifier.ALT -> "Alt+"
            else -> ""
        }
        val name = if (key.type == InputConstants.Type.MOUSE) {
            when (key.value) {
                0 -> "ЛКМ"
                1 -> "ПКМ"
                2 -> "СКМ"
                else -> "M${key.value + 1}"
            }
        } else {
            key.displayName.string.let { if (it.length == 1) it.uppercase() else it }
        }
        return prefix + name
    }
}

@Composable
fun KeyHint(mappingName: String, label: String? = null, modifier: Modifier = Modifier) {
    KeyHint(remember(mappingName) { UiKeyNames.find(mappingName) }, label, modifier)
}

@Composable
fun KeyHint(mapping: KeyMapping?, label: String? = null, modifier: Modifier = Modifier) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    var keyName by remember(mapping) { mutableStateOf(UiKeyNames.shortName(mapping)) }
    LaunchedEffect(mapping) {
        while (isActive) {
            withFrameNanos { }
            val next = UiKeyNames.shortName(mapping)
            if (next != keyName) keyName = next
        }
    }
    Row(modifier = Modifier.gap(4f).alignItems(UiAlign.START, UiAlign.CENTER).then(modifier)) {
        Box(
            modifier = Modifier
                .padding(4f, 2f, 4f, 3f)
                .background(colors.surfaceRaised)
                .border(1f, colors.border, 3f)
                .shadow(offsetY = 1.5f, blur = 0f, color = withAlpha(0xFF000000.toInt(), 0x90))
                .minSize(minWidth = 13f),
        ) {
            Text(
                keyName ?: "—",
                modifier = Modifier
                    .align(UiAlign.CENTER, UiAlign.CENTER)
                    .textWrap(false)
                    .foreground(if (keyName == null) colors.textMuted else colors.text)
                    .fontStyle(bold = true),
            )
        }
        if (label != null) {
            Text(label, modifier = Modifier.textWrap(false).foreground(colors.text))
        }
    }
}

@Composable
fun KeyHintRow(vararg hints: Pair<String, String>, modifier: Modifier = Modifier) {
    Row(modifier = Modifier.gap(10f).alignItems(UiAlign.START, UiAlign.CENTER).then(modifier)) {
        for ((mapping, label) in hints) {
            KeyHint(mapping, label)
        }
    }
}

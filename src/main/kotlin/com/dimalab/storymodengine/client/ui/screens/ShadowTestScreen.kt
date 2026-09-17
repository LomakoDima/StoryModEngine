package com.dimalab.storymodengine.client.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.api.ui.annotation.UiScreen
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiContent
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiScreenDefinition
import com.dimalab.storymodengine.client.ui.UiShadow
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.backdropBlur
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.backgroundGradient
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.elevation
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.motion.UiEasing
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.opacity
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.pressed
import com.dimalab.storymodengine.client.ui.rotate
import com.dimalab.storymodengine.client.ui.scale
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.shadow
import com.dimalab.storymodengine.client.ui.shadows
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.transition
import com.dimalab.storymodengine.client.ui.translate

@UiScreen("shadow_test")
fun defineShadowTest(): UiScreenDefinition = UiScreenDefinition(
    id = "shadow_test",
    closeOnEscape = true,
    content = {
        val theme = LocalUiTheme.current
        val colors = theme.colors
        var toggled by remember { mutableStateOf(false) }

        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            Column(
                modifier = Modifier
                    .align(UiAlign.CENTER, UiAlign.CENTER)
                    .padding(16f)
                    .gap(16f)
                    .background(0xFFD9DEE6.toInt())
                    .borderRadius(10f)
                    .foreground(0xFF1E2127.toInt()),
            ) {
                row("Elevation 0-3 (theme)") {
                    for (level in 0..3) {
                        card("level $level", Modifier.background(0xFFFFFFFF.toInt()).then(theme.elevation(level)))
                    }
                }
                row("Hover rises, press sinks, click toggles") {
                    card(
                        if (toggled) "on" else "off",
                        Modifier
                            .background(if (toggled) colors.accent else 0xFFFFFFFF.toInt())
                            .foreground(if (toggled) colors.onAccent else 0xFF1E2127.toInt())
                            .cursor(UiCursorShape.POINTER)
                            .shadow(offsetY = 2f, blur = 4f, color = 0x40000000)
                            .transition("all", 180, UiEasing.EASE_OUT)
                            .hovered { shadow(offsetY = 8f, blur = 16f, color = 0x55000000).translate(0f, -2f) }
                            .pressed { shadow(offsetY = 1f, blur = 2f, color = 0x50000000).translate(0f, 0f) }
                            .onClick { toggled = !toggled },
                    )
                    card(
                        "hover: glow",
                        Modifier
                            .background(0xFF2A2E36.toInt())
                            .foreground(0xFFE3E8F0.toInt())
                            .transition("all", 250, UiEasing.EASE_OUT)
                            .hovered { shadow(offsetY = 0f, blur = 14f, spread = 2f, color = 0xC05B9BF0.toInt()) },
                    )
                }
                row("Inset, glow, negative spread, several") {
                    card("inset", Modifier.background(0xFFE8ECF2.toInt()).shadow(offsetY = 2f, blur = 6f, color = 0x70000000, inset = true))
                    card(
                        "glow",
                        Modifier.background(0xFF1E2127.toInt()).foreground(0xFFFFD27A.toInt())
                            .shadow(offsetY = 0f, blur = 12f, spread = 1f, color = 0xD0FFAA33.toInt()),
                    )
                    card("spread -4", Modifier.background(0xFFFFFFFF.toInt()).shadow(offsetY = 10f, blur = 10f, spread = -4f, color = 0x80000000.toInt()))
                    card(
                        "several",
                        Modifier.background(0xFFFFFFFF.toInt()).shadows(
                            UiShadow(offsetX = -6f, offsetY = -6f, blur = 8f, color = 0x70FF5555),
                            UiShadow(offsetX = 6f, offsetY = 6f, blur = 8f, color = 0x705555FF),
                            UiShadow(offsetY = 1f, blur = 2f, spread = 1f, color = 0x30000000, inset = true),
                        ),
                    )
                }
                row("Transformed, glass, layered, faded") {
                    card("rotated", Modifier.background(0xFFFFFFFF.toInt()).rotate(-8f).scale(1.1f).then(theme.elevation(2)))
                    Box(
                        modifier = Modifier
                            .size(UiLength.Px(84f), UiLength.Px(46f))
                            .borderRadius(8f)
                            .backgroundGradient(0xFFFF5E62.toInt(), 0xFF5B9BF0.toInt(), 45f),
                    ) {
                        Box(
                            modifier = Modifier
                                .align(UiAlign.CENTER, UiAlign.CENTER)
                                .size(UiLength.Px(60f), UiLength.Px(30f))
                                .borderRadius(6f)
                                .backdropBlur(3f)
                                .background(0x40FFFFFF)
                                .border(1f, 0x60FFFFFF, 6f)
                                .shadow(offsetY = 4f, blur = 8f, color = 0x90000000.toInt()),
                        ) {
                            Text("glass", modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).foreground(0xFFFFFFFF.toInt()))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(UiLength.Px(70f), UiLength.Px(40f))
                            .scrollable()
                            .padding(4f)
                            .background(0xFFFFFFFF.toInt())
                            .borderRadius(6f)
                            .then(theme.elevation(2)),
                    ) {
                        Column(modifier = Modifier.gap(2f)) {
                            for (i in 1..6) Text("scroll $i", modifier = Modifier.fontSize(8f))
                        }
                    }
                    card("50%", Modifier.background(0xFFFFFFFF.toInt()).opacity(0.5f).then(theme.elevation(2)))
                }
            }
        }
    },
)

@Composable
private fun row(title: String, content: UiContent) {
    Column(modifier = Modifier.gap(8f)) {
        Text(title, modifier = Modifier.fontStyle(bold = true).foreground(0xFF4A5160.toInt()))
        Row(modifier = Modifier.gap(18f).alignItems(UiAlign.START, UiAlign.CENTER), content = content)
    }
}

@Composable
private fun card(label: String, look: Modifier) {
    Box(modifier = Modifier.size(UiLength.Px(70f), UiLength.Px(40f)).borderRadius(6f) then look) {
        Text(label, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER))
    }
}

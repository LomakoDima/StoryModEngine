package com.dimalab.storymodengine.client.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.api.ui.annotation.UiScreen
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Popup
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Slider
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiPopupAlignment
import com.dimalab.storymodengine.client.ui.UiScreenDefinition
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.clip
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.position
import com.dimalab.storymodengine.client.ui.pressed
import com.dimalab.storymodengine.client.ui.rotate
import com.dimalab.storymodengine.client.ui.scale
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.translate
import com.dimalab.storymodengine.client.ui.width

private val MenuPanel = Modifier
    .background(0xF0202630.toInt())
    .border(1f, 0xFF5A6474.toInt(), radius = 4f)
    .padding(3f)
    .gap(2f)

/**
 * Example/reference content, not part of the framework — a check that input lands where things are drawn.
 *
 * Every target lights up under the cursor with no transition, so its real hit area is visible at a glance, and
 * the line at the top names the last thing clicked. Row 1: transformed targets. Row 2: a child sticking out of a
 * plain box (clickable) and of a clip box (cut off), plus a scrolling list. Row 3: a slider inside a scaled box.
 * Row 4: a dropdown with a submenu, a tall popup that has to open above, and a modal.
 */
@UiScreen("input_test")
fun defineInputTest(): UiScreenDefinition = UiScreenDefinition(
    id = "input_test",
    closeOnEscape = true,
    content = {
        var last by remember { mutableStateOf("nothing yet") }
        var sliderValue by remember { mutableStateOf(0.3f) }
        var menuOpen by remember { mutableStateOf(false) }
        var submenuOpen by remember { mutableStateOf(false) }
        var tallOpen by remember { mutableStateOf(false) }
        var modalOpen by remember { mutableStateOf(false) }

        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            Column(
                modifier = Modifier
                    .align(UiAlign.CENTER, UiAlign.CENTER)
                    .background(0xE01B2028.toInt())
                    .border(1f, 0xFF5A6474.toInt(), radius = 8f)
                    .padding(10f)
                    .gap(5f),
            ) {
                Text("last click: $last", modifier = Modifier.fontSize(9f).foreground(0xFFF5A524.toInt()))

                caption("transformed:  rotate 25  |  scale 1.6  |  translate 24, 6  —  the highlight follows the drawn shape")
                Row(modifier = Modifier.gap(28f).padding(12f, 10f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    target("rotated", Modifier.rotate(25f)) { last = "rotated" }
                    target("scaled", Modifier.scale(1.6f)) { last = "scaled" }
                    target("moved", Modifier.translate(24f, 6f)) { last = "moved" }
                }

                caption("overflow:  outside a plain box  |  outside a clip box  |  scrolling list")
                Row(modifier = Modifier.gap(40f)) {
                    Box(modifier = Modifier.size(UiLength.Px(90f), UiLength.Px(24f)).background(0xFF262C36.toInt()).borderRadius(4f)) {
                        target("sticks out", Modifier.position(52f, 3f)) { last = "sticks out of a plain box" }
                    }
                    Box(modifier = Modifier.size(UiLength.Px(90f), UiLength.Px(24f)).background(0xFF262C36.toInt()).borderRadius(4f).clip()) {
                        target("cut off", Modifier.position(52f, 3f)) { last = "inside the clip box" }
                    }
                    Column(
                        modifier = Modifier
                            .size(UiLength.Px(90f), UiLength.Px(44f))
                            .scrollable()
                            .background(0xFF262C36.toInt())
                            .borderRadius(4f)
                            .padding(2f)
                            .gap(2f),
                    ) {
                        for (row in 1..6) {
                            target("row $row") { last = "list row $row" }
                        }
                    }
                }

                caption("slider in a box scaled 1.5:  the thumb stays under the cursor  —  ${"%.2f".format(sliderValue)}")
                Box(modifier = Modifier.padding(30f, 4f)) {
                    Box(modifier = Modifier.scale(1.5f).translate(12f, 0f)) {
                        Slider(
                            value = sliderValue,
                            onValueChange = { sliderValue = it },
                            modifier = Modifier.size(UiLength.Px(100f), UiLength.Px(12f)),
                        )
                    }
                }

                caption("popups:  dropdown with a submenu  |  tall popup opens above  |  modal")
                Row(modifier = Modifier.gap(10f)) {
                    Box(modifier = buttonLook().onClick { menuOpen = true }) {
                        Text("menu v")
                        if (menuOpen) {
                            Popup(onDismiss = { menuOpen = false; submenuOpen = false }) {
                                Column(modifier = MenuPanel) {
                                    target("first") { last = "menu: first"; menuOpen = false }
                                    target("second") { last = "menu: second"; menuOpen = false }
                                    Box(modifier = buttonLook().onClick { submenuOpen = true }) {
                                        Text("more >")
                                        if (submenuOpen) {
                                            Popup(alignment = UiPopupAlignment.BELOW_END, onDismiss = { submenuOpen = false }) {
                                                Column(modifier = MenuPanel) {
                                                    target("nested a") { last = "submenu: a"; menuOpen = false; submenuOpen = false }
                                                    target("nested b") { last = "submenu: b"; menuOpen = false; submenuOpen = false }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Box(modifier = buttonLook().onClick { tallOpen = true }) {
                        Text("tall popup")
                        if (tallOpen) {
                            Popup(onDismiss = { tallOpen = false }) {
                                Column(modifier = MenuPanel.size(UiLength.Px(120f), UiLength.Px(150f)).padding(6f).gap(6f)) {
                                    Text("150 tall: no room below this button, so it opens above it.")
                                    target("close") { tallOpen = false }
                                }
                            }
                        }
                    }
                    Box(modifier = buttonLook().onClick { modalOpen = true }) {
                        Text("modal")
                        if (modalOpen) {
                            Popup(alignment = UiPopupAlignment.CENTER, modal = true, dismissOnOutside = false) {
                                Column(modifier = MenuPanel.width(UiLength.Px(180f)).padding(8f).gap(6f)) {
                                    Text("Modal: nothing behind it reacts to hover or clicks, and Esc does not close the screen.")
                                    target("close") { modalOpen = false; last = "modal closed" }
                                }
                            }
                        }
                    }
                }
            }
        }
    },
)

@Composable
private fun caption(text: String) {
    Text(text, modifier = Modifier.fontSize(8f).foreground(0xFF9AA4B2.toInt()))
}

private fun buttonLook(): Modifier = Modifier
    .padding(8f, 4f)
    .background(0xFF2E3440.toInt())
    .border(1f, 0xFF4C566A.toInt(), radius = 3f)
    .hovered { background(0xFF5E81AC.toInt()) }
    .pressed { background(0xFF88C0D0.toInt()) }

/** A target lights up instantly under the cursor, so its true hit area is what you see. */
@Composable
private fun target(label: String, placement: Modifier = Modifier, action: () -> Unit) {
    Box(modifier = placement.then(buttonLook()).onClick { action() }) {
        Text(label)
    }
}

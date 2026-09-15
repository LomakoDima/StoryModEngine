package com.dimalab.storymodengine.client.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.api.ui.annotation.UiScreen
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.NumberField
import com.dimalab.storymodengine.client.ui.ProgressBar
import com.dimalab.storymodengine.client.ui.RadioGroup
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Slider
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.Tooltip
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiCheckboxVariant
import com.dimalab.storymodengine.client.ui.UiContent
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiPopupAlignment
import com.dimalab.storymodengine.client.ui.UiScreenDefinition
import com.dimalab.storymodengine.client.ui.UiTextFilter
import com.dimalab.storymodengine.client.ui.UiThemeProvider
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.disabled
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.width
import java.util.Locale

/**
 * Example/reference content, not part of the framework — every built-in widget with its states, in one scrolling panel.
 * The line at the bottom shows every value, so what a widget reports can be checked against what it shows.
 */
@UiScreen("widgets_test")
fun defineWidgetsTest(): UiScreenDefinition = UiScreenDefinition(
    id = "widgets_test",
    closeOnEscape = true,
    content = {
        val theme = LocalUiTheme.current
        val colors = theme.colors
        var clicks by remember { mutableStateOf(0) }
        var lastAction by remember { mutableStateOf("-") }
        var agree by remember { mutableStateOf(true) }
        var music by remember { mutableStateOf(false) }
        var difficulty by remember { mutableStateOf("Normal") }
        var volume by remember { mutableStateOf(0.6f) }
        var steps by remember { mutableStateOf(5f) }
        var name by remember { mutableStateOf("") }
        var secret by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("42") }
        var notes by remember { mutableStateOf("A multi-line field.\nEnter adds a line, and a long line wraps at the width of the field.") }
        var price by remember { mutableStateOf(12.5) }
        var biome by remember { mutableStateOf<String?>(null) }
        var groupDisabled by remember { mutableStateOf(false) }
        var nested by remember { mutableStateOf(true) }

        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            Column(
                modifier = Modifier
                    .align(UiAlign.CENTER, UiAlign.CENTER)
                    .size(UiLength.Px(560f), UiLength.Percent(92f))
                    .scrollable()
                    .background(0xE01B2028.toInt())
                    .border(1f, 0xFF5A6474.toInt(), radius = 8f)
                    .padding(10f)
                    .gap(9f)
                    .foreground(colors.text),
            ) {
                Text("Tab walks the focus, Shift+Tab goes back; Esc closes an open list first.", modifier = Modifier.foreground(colors.textMuted))

                section("Buttons") {
                    Row(modifier = Modifier.gap(6f)) {
                        Button("Primary", { clicks++; lastAction = "primary" }, variant = UiButtonVariant.PRIMARY)
                        Button("Secondary", { clicks++; lastAction = "secondary" })
                        Button("Ghost", { clicks++; lastAction = "ghost" }, variant = UiButtonVariant.GHOST)
                        Button("Danger", { clicks++; lastAction = "danger" }, variant = UiButtonVariant.DANGER)
                        Button("Disabled", { lastAction = "disabled clicked?!" }, enabled = false)
                    }
                }

                section("Choices") {
                    Row(modifier = Modifier.gap(14f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                        Checkbox(agree, { agree = it }, label = "I agree")
                        Checkbox(music, { music = it }, label = "Music", variant = UiCheckboxVariant.SWITCH)
                        RadioGroup(listOf("Easy", "Normal", "Hard"), difficulty, { difficulty = it }, horizontal = true)
                    }
                }

                section("Sliders and progress") {
                    Row(modifier = Modifier.gap(12f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                        Slider(value = volume, onValueChange = { volume = it })
                        Slider(value = steps, min = 0f, max = 10f, step = 1f, onValueChange = { steps = it })
                        Slider(value = 0.3f, enabled = false)
                    }
                    Row(modifier = Modifier.gap(12f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                        ProgressBar(volume)
                        ProgressBar(null)
                    }
                }

                section("Text fields") {
                    Row(modifier = Modifier.gap(6f)) {
                        TextField(name, { name = it }, placeholder = "Name", onSubmit = { lastAction = "submitted '$name'" })
                        TextField(secret, { secret = it }, placeholder = "Password", password = true)
                        TextField(amount, { amount = it }, placeholder = "Integer, 5 max", filter = UiTextFilter.INTEGER, maxLength = 5)
                    }
                    Row(modifier = Modifier.gap(6f)) {
                        TextField(notes, { notes = it }, singleLine = false, maxLines = 5, modifier = Modifier.width(UiLength.Px(260f)))
                        Column(modifier = Modifier.gap(6f)) {
                            TextField("Read-only: select and copy me", {}, readOnly = true)
                            TextField("Disabled", {}, enabled = false)
                        }
                    }
                }

                section("Number and dropdown") {
                    Row(modifier = Modifier.gap(12f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                        NumberField(price, { price = it }, min = 0.0, max = 100.0, step = 0.5, decimals = 1)
                        Dropdown(Biomes, biome, { biome = it }, placeholder = "Biome…")
                    }
                }

                section("Tooltips") {
                    Row(modifier = Modifier.gap(6f)) {
                        Tooltip("Saves the world") {
                            Button("Save", { lastAction = "save" })
                        }
                        Tooltip("Cannot be undone", alignment = UiPopupAlignment.BELOW_START) {
                            Button("Delete", { lastAction = "delete" }, variant = UiButtonVariant.DANGER)
                        }
                    }
                }

                section("Inheritance and disabling") {
                    Row(modifier = Modifier.gap(12f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                        Box(modifier = Modifier.foreground(0xFFFF8A7A.toInt()).padding(5f).border(1f, colors.border, 4f)) {
                            Column {
                                Text("foreground is set on the Box")
                                Text("and reaches both labels")
                            }
                        }
                        Checkbox(groupDisabled, { groupDisabled = it }, label = "Disable the group")
                        Row(modifier = Modifier.disabled(groupDisabled).gap(6f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                            Button("Inside", { lastAction = "inside" })
                            TextField("group field", {}, modifier = Modifier.width(UiLength.Px(80f)))
                            Checkbox(nested, { nested = it }, label = "Nested")
                        }
                    }
                }

                section("Theme") {
                    val green = theme.copy(
                        colors = colors.copy(
                            accent = 0xFF3FB27F.toInt(),
                            accentHover = 0xFF55C792.toInt(),
                            accentPressed = 0xFF2F9468.toInt(),
                        ),
                    )
                    UiThemeProvider(green) {
                        Row(modifier = Modifier.gap(10f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                            Button("Green accent", { lastAction = "green" }, variant = UiButtonVariant.PRIMARY)
                            Checkbox(true, {}, label = "Green check")
                            Slider(value = 0.5f)
                        }
                    }
                }

                Text(
                    "clicks $clicks | last: $lastAction | agree $agree | music $music | $difficulty | volume " +
                            String.format(Locale.ROOT, "%.2f", volume) + " | steps ${steps.toInt()} | name '$name' | " +
                            "password ${secret.length} chars | amount '$amount' | price $price | biome ${biome ?: "-"}",
                    modifier = Modifier.foreground(colors.textMuted),
                )
            }
        }
    },
)

@Composable
private fun section(title: String, content: UiContent) {
    Column(modifier = Modifier.gap(4f)) {
        Text(title, modifier = Modifier.foreground(0xFF9FB4D6.toInt()))
        content()
    }
}

private val Biomes = listOf(
    "Badlands", "Bamboo Jungle", "Beach", "Birch Forest", "Cherry Grove", "Dark Forest", "Desert", "Dripstone Caves",
    "Flower Forest", "Frozen Peaks", "Grove", "Jungle", "Lush Caves", "Mangrove Swamp", "Meadow", "Mushroom Fields",
    "Plains", "Savanna", "Snowy Plains", "Taiga",
)

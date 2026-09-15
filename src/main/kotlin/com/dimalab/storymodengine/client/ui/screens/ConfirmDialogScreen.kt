package com.dimalab.storymodengine.client.ui.screens

import com.dimalab.storymodengine.api.ui.annotation.UiScreen
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.LocalUiData
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiScreenDefinition
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.backgroundGradient
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.opacity
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size

/**
 * Example/reference content, not part of the framework itself — the worked end-to-end example from
 * the approved plan. Server-side half (seeds `message`, reacts to `action`) is
 * `common/ui/screens/ConfirmDialogHandlers.java`; `.sme` trigger is one line: `open_ui
 * "confirm_dialog"`.
 */
@UiScreen("confirm_dialog")
fun defineConfirmDialog(): UiScreenDefinition = UiScreenDefinition(
    id = "confirm_dialog",
    closeOnEscape = true,
    content = {
        val data = LocalUiData.current
        val message = data.getString("message", "Are you sure?")
        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            Column(
                modifier = Modifier
                    .align(UiAlign.CENTER, UiAlign.CENTER)
                    .backgroundGradient(0xF02E3440.toInt(), 0xF01B2028.toInt(), angleDegrees = 90f)
                    .border(1f, 0xFF5A6474.toInt(), radius = 8f)
                    .opacity(0.92f)
                    .padding(16f)
                    .gap(10f),
            ) {
                Text(message, modifier = Modifier.fontSize(14f))
                Row(modifier = Modifier.gap(8f).align(UiAlign.CENTER, UiAlign.START)) {
                    Text(
                        "Confirm",
                        modifier = Modifier
                            .padding(10f, 5f)
                            .backgroundGradient(0xFF4CAF50.toInt(), 0xFF2E7D32.toInt(), angleDegrees = 90f)
                            .borderRadius(4f)
                            .onClick { sendEvent { putString("action", "confirm") } },
                    )
                    Text(
                        "Cancel",
                        modifier = Modifier
                            .padding(10f, 5f)
                            .backgroundGradient(0xFFE57373.toInt(), 0xFFB71C1C.toInt(), angleDegrees = 90f)
                            .borderRadius(4f)
                            .onClick { sendEvent { putString("action", "cancel") } },
                    )
                }
            }
        }
    },
)

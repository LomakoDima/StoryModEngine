package com.dimalab.storymodengine.client.ui.screens

import com.dimalab.storymodengine.api.ui.annotation.UiHud
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.LocalUiData
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.backdropBlur
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.hud.HudAlignment
import com.dimalab.storymodengine.client.ui.hud.HudAnchor
import com.dimalab.storymodengine.client.ui.hud.UiHudDefinition
import com.dimalab.storymodengine.client.ui.hud.UiHudLayer
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.textWrap

/**
 * Example/reference content, not part of the framework — a HUD overlay shown through a server session: its handler in
 * `ConfirmDialogHandlers` pushes the world time every second, and the panel follows it while the player plays.
 * `/sme ui hud show hud_test`, `/sme ui hud hide hud_test`.
 */
@UiHud("hud_test")
fun defineHudTest(): UiHudDefinition = UiHudDefinition(
    id = "hud_test",
    layer = UiHudLayer.HUD,
    content = {
        val data = LocalUiData.current
        val colors = LocalUiTheme.current.colors
        HudAnchor(HudAlignment.CENTER_RIGHT) {
            Column(
                modifier = Modifier
                    .padding(8f, 6f)
                    .gap(2f)
                    .backdropBlur(3f)
                    .background(0xB0161A22.toInt())
                    .border(1f, colors.border, 6f)
                    .foreground(colors.text),
            ) {
                Text("hud_test", modifier = Modifier.fontStyle(bold = true).textWrap(false))
                Text("World time " + data.getString("time", "--:--"), modifier = Modifier.textWrap(false))
                Text("pushed by the server every second", modifier = Modifier.foreground(colors.textMuted).textWrap(false))
            }
        }
    },
)

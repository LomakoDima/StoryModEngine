package com.dimalab.storymodengine.client.ui

import com.dimalab.storymodengine.client.ui.hud.UiHudHost
import com.dimalab.storymodengine.client.ui.hud.UiHudRegistry
import com.dimalab.storymodengine.client.ui.screen.SmeUiScreen
import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.ui.network.OpenUiScreenPacket
import com.dimalab.storymodengine.common.ui.network.PatchUiDataPacket
import com.dimalab.storymodengine.common.ui.network.ShowUiHudPacket
import net.minecraft.client.Minecraft

object ClientUiPlayer {

    @JvmStatic
    fun onOpen(packet: OpenUiScreenPacket) {
        val definition = UiScreenRegistry.get(packet.screenId())
        if (definition == null) {
            EngineLog.channel("Ui").warn("OpenUiScreenPacket: no screen registered under id '{}'", packet.screenId())
            return
        }
        Minecraft.getInstance().setScreen(SmeUiScreen(packet.sessionId(), definition, packet.state()))
    }

    @JvmStatic
    fun onShowHud(packet: ShowUiHudPacket) {
        val definition = UiHudRegistry.get(packet.hudId())
        if (definition == null) {
            EngineLog.channel("Ui").warn("ShowUiHudPacket: no HUD overlay registered under id '{}'", packet.hudId())
            return
        }
        UiHudHost.show(definition, packet.sessionId(), packet.state())
    }

    @JvmStatic
    fun onPatch(packet: PatchUiDataPacket) {
        val screen = Minecraft.getInstance().screen
        if (screen is SmeUiScreen && screen.sessionId == packet.sessionId()) {
            screen.applyPatch(packet.patch(), packet.removed())
            return
        }
        UiHudHost.applyPatch(packet.sessionId(), packet.patch(), packet.removed())
    }

    @JvmStatic
    fun onClosedByServer(sessionId: Int) {
        val screen = Minecraft.getInstance().screen
        if (screen is SmeUiScreen && screen.sessionId == sessionId) {
            screen.closedByServer = true
            Minecraft.getInstance().setScreen(null)
            return
        }
        UiHudHost.hideSession(sessionId)
    }
}

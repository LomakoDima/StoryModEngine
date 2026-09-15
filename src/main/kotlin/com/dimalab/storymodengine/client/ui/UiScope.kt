package com.dimalab.storymodengine.client.ui

import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.network.Network
import com.dimalab.storymodengine.common.ui.network.UiEventPacket
import net.minecraft.nbt.CompoundTag

/**
 * The receiver every screen's and HUD overlay's `content` composes under — its one job is [sendEvent], the client→server
 * half of the click round trip: builds a free-form `CompoundTag` payload (using vanilla `CompoundTag`'s own
 * `putString`/`putInt`/... directly as the builder, no separate builder type needed) and sends it as a [UiEventPacket]
 * tagged with this session's id. The server-side [com.dimalab.storymodengine.common.ui.UiSession.onEvent] handler
 * receives the exact same payload — matched by string-key convention, the same free-form-NBT shape HollowEngine's own
 * click→server flow uses.
 *
 * [sessionId] is null for UI the client shows on its own (the engine's built-in HUD overlays); there is no server
 * session to send to, so [sendEvent] does nothing there.
 */
class UiScope internal constructor(val sessionId: Int?) {

    private var warnedWithoutSession = false

    fun sendEvent(block: CompoundTag.() -> Unit) {
        val id = sessionId
        if (id == null) {
            if (!warnedWithoutSession) {
                warnedWithoutSession = true
                EngineLog.channel("Ui").warn("sendEvent from UI shown without a server session — nothing is sent")
            }
            return
        }
        val payload = CompoundTag()
        payload.block()
        Network.sendToServer(UiEventPacket(id, payload))
    }
}

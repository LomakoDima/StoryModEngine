package com.dimalab.storymodengine.client.ui

import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.network.Network
import com.dimalab.storymodengine.common.ui.network.UiEventPacket
import net.minecraft.nbt.CompoundTag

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

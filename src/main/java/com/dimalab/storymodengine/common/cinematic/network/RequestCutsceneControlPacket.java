package com.dimalab.storymodengine.common.cinematic.network;

import com.dimalab.storymodengine.common.cinematic.CinematicManager;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

@Packet
public record RequestCutsceneControlPacket(ResourceLocation cutsceneId, CutsceneControlAction action, int tickArg, float speedArg)
        implements ServerboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        if (sender == null) {
            EngineLog.channel("Cinematic").warn("RequestCutsceneControlPacket received with no sender — dropping");
            return;
        }
        CinematicManager.handleControlRequest(sender, cutsceneId, action, tickArg, speedArg);
    }
}

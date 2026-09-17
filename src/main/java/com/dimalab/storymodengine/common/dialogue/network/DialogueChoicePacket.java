package com.dimalab.storymodengine.common.dialogue.network;

import com.dimalab.storymodengine.common.dialogue.DialogueSystem;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

@Packet
public record DialogueChoicePacket(ResourceLocation dialogueId, String transitionId) implements ServerboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        if (sender == null) {
            EngineLog.channel("Dialogue").warn("DialogueChoicePacket received with no sender — dropping");
            return;
        }
        DialogueSystem.selectChoice(sender, dialogueId, transitionId);
    }
}

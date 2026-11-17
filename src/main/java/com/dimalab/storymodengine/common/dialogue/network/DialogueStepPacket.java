package com.dimalab.storymodengine.common.dialogue.network;

import com.dimalab.storymodengine.client.dialogue.ClientDialoguePlayer;
import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Optional;

@Packet
public record DialogueStepPacket(ResourceLocation dialogueId, String nodeId, int entryIndex, List<String> availableChoiceIds,
                                 Optional<String> lineText, List<String> choiceTexts)
        implements ClientboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ClientDialoguePlayer.onStep(this);
    }
}

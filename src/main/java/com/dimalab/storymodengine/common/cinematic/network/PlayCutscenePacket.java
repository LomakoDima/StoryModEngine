package com.dimalab.storymodengine.common.cinematic.network;

import com.dimalab.storymodengine.client.cinematic.ClientCutscenePlayer;
import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.cinematic.anchor.CutsceneAnchor;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

@Packet
public record PlayCutscenePacket(ResourceLocation cutsceneId, Map<String, Integer> actorEntityIds, int startTick,
                                 CutsceneAnchor anchor)
        implements ClientboundPacket, PacketHandler {

    public PlayCutscenePacket(ResourceLocation cutsceneId, Map<String, Integer> actorEntityIds, int startTick) {
        this(cutsceneId, actorEntityIds, startTick, CutsceneAnchor.RECORDED);
    }

    @Override
    public void handle(PacketContext context) {
        ClientCutscenePlayer.play(cutsceneId, actorEntityIds, startTick, anchor == null ? CutsceneAnchor.RECORDED : anchor);
    }
}

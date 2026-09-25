package com.dimalab.storymodengine.common.vfx;

import com.dimalab.storymodengine.common.network.Network;
import com.dimalab.storymodengine.common.vfx.network.VfxParamPacket;
import com.dimalab.storymodengine.common.vfx.network.VfxStopPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;

public final class ServerEffectHandle {

    private final int netId;
    private final ResourceLocation effect;
    private final ServerLevel level;
    private final List<UUID> recipients;
    private boolean stopped;

    ServerEffectHandle(int netId, ResourceLocation effect, ServerLevel level, List<UUID> recipients) {
        this.netId = netId;
        this.effect = effect;
        this.level = level;
        this.recipients = recipients;
    }

    public int netId() {
        return netId;
    }

    public ResourceLocation effect() {
        return effect;
    }

    public boolean isStopped() {
        return stopped;
    }

    public int recipientCount() {
        return recipients.size();
    }

    public ServerEffectHandle setParam(String name, double value) {
        if (!stopped) {
            send(new VfxParamPacket(netId, name, value));
        }
        return this;
    }

    public ServerEffectHandle setColor(String name, int argb) {
        return setParam(name, argb);
    }

    public void stop() {
        stop(false);
    }

    public void stop(boolean immediate) {
        if (stopped) {
            return;
        }
        stopped = true;
        send(new VfxStopPacket(netId, immediate));
    }

    private void send(Object packet) {
        for (UUID id : recipients) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null) {
                Network.sendToPlayer(player, packet);
            }
        }
    }
}

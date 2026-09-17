package com.dimalab.storymodengine.common.network.context;

import com.dimalab.storymodengine.client.network.context.ClientLevelLookup;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

import java.util.concurrent.CompletableFuture;

public final class PacketContext {

    private final NetworkEvent.Context forge;

    public PacketContext(NetworkEvent.Context forge) {
        this.forge = forge;
    }

    public ServerPlayer sender() {
        return forge.getSender();
    }

    public Level level() {
        ServerPlayer player = forge.getSender();
        if (player != null) {
            return player.level();
        }
        return isClient() ? ClientLevelLookup.get() : null;
    }

    public NetworkDirection direction() {
        return forge.getDirection();
    }

    public boolean isClient() {
        return forge.getDirection().getReceptionSide().isClient();
    }

    public boolean isServer() {
        return forge.getDirection().getReceptionSide().isServer();
    }

    public CompletableFuture<Void> enqueue(Runnable task) {
        return forge.enqueueWork(task);
    }
}

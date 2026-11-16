package com.dimalab.storymodengine.common.network;

import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class Network {

    private static final Map<Class<?>, SimpleChannel> CHANNELS = new ConcurrentHashMap<>();

    private Network() {
    }

    static void bind(Class<?> packetType, SimpleChannel channel) {
        CHANNELS.put(packetType, channel);
    }

    private static SimpleChannel channelFor(Object packet) {
        SimpleChannel channel = CHANNELS.get(packet.getClass());
        if (channel == null) {
            throw new IllegalArgumentException("Packet type " + packet.getClass().getName()
                    + " was never registered — is it annotated @Packet, and was "
                    + "EngineBootstrap.init(modEventBus) called for its mod?");
        }
        return channel;
    }

    public static <T> void sendToServer(T packet) {
        if (!com.dimalab.storymodengine.client.network.ClientConnection.isConnected()) {
            EngineLog.channel("Network").debug("Skipped {} → SERVER: no connection", packet.getClass().getSimpleName());
            return;
        }
        EngineLog.channel("Network").trace("Sending {} → SERVER", packet.getClass().getSimpleName());
        channelFor(packet).sendToServer(packet);
    }

    public static <T> void sendToPlayer(ServerPlayer player, T packet) {
        EngineLog.channel("Network").trace(
                "Sending {} → PLAYER {}", packet.getClass().getSimpleName(), player.getGameProfile().getName());
        channelFor(packet).send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static <T> void sendToAll(T packet) {
        EngineLog.channel("Network").trace("Sending {} → ALL", packet.getClass().getSimpleName());
        channelFor(packet).send(PacketDistributor.ALL.noArg(), packet);
    }

    public static <T> void sendToTracking(Entity entity, T packet) {
        EngineLog.channel("Network").trace(
                "Sending {} → TRACKING {}", packet.getClass().getSimpleName(), entity.getName().getString());
        channelFor(packet).send(PacketDistributor.TRACKING_ENTITY.with(() -> entity), packet);
    }

    public static <T> void sendToTrackingAndSelf(Entity entity, T packet) {
        EngineLog.channel("Network").trace(
                "Sending {} → TRACKING_AND_SELF {}", packet.getClass().getSimpleName(), entity.getName().getString());
        channelFor(packet).send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), packet);
    }
}

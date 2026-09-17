package com.dimalab.storymodengine.api.network;

import net.minecraftforge.network.NetworkDirection;

import java.util.Optional;

public enum PacketDirection {
    CLIENT_TO_SERVER(NetworkDirection.PLAY_TO_SERVER),
    SERVER_TO_CLIENT(NetworkDirection.PLAY_TO_CLIENT),
    BIDIRECTIONAL(null);

    private final NetworkDirection forge;

    PacketDirection(NetworkDirection forge) {
        this.forge = forge;
    }

    public Optional<NetworkDirection> forge() {
        return Optional.ofNullable(forge);
    }

    public static PacketDirection of(Class<?> type) {
        boolean serverbound = ServerboundPacket.class.isAssignableFrom(type);
        boolean clientbound = ClientboundPacket.class.isAssignableFrom(type);
        if (serverbound && clientbound) {
            return null;
        }
        if (serverbound) {
            return CLIENT_TO_SERVER;
        }
        if (clientbound) {
            return SERVER_TO_CLIENT;
        }
        return BIDIRECTIONAL;
    }
}

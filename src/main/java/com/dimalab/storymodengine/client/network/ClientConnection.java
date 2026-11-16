package com.dimalab.storymodengine.client.network;

import net.minecraft.client.Minecraft;

public final class ClientConnection {

    private ClientConnection() {
    }

    public static boolean isConnected() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft != null && minecraft.getConnection() != null;
    }
}

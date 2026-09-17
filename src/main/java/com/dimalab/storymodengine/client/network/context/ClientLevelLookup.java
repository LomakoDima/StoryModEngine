package com.dimalab.storymodengine.client.network.context;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

public final class ClientLevelLookup {

    private ClientLevelLookup() {
    }

    public static Level get() {
        return Minecraft.getInstance().level;
    }
}

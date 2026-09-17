package com.dimalab.storymodengine.api.network;

import com.dimalab.storymodengine.common.network.context.PacketContext;

@FunctionalInterface
public interface PacketHandler {

    void handle(PacketContext context);
}

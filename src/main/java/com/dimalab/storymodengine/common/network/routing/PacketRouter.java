package com.dimalab.storymodengine.common.network.routing;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import com.dimalab.storymodengine.common.network.registry.PacketDescriptor;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public final class PacketRouter {

    private PacketRouter() {
    }

    public static <T> T decode(String modId, PacketDescriptor<T> descriptor, FriendlyByteBuf buf) {
        try {
            return descriptor.serializer().read(buf);
        } catch (Exception e) {
            EngineLog.channel("Network").warn(
                    "[{}] Malformed {} packet, dropping: {}", modId, descriptor.type().getSimpleName(), e.toString());
            return null;
        }
    }

    public static <T> void route(String modId, PacketDescriptor<T> descriptor, T packet,
                                  Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context forgeContext = contextSupplier.get();
        PacketContext context = new PacketContext(forgeContext);
        String side = context.isServer() ? "CLIENT" : "SERVER";

        try {
            if (packet instanceof PacketHandler handler) {
                EngineLog.channel("Network").trace(
                        "[{}] Received {} ← {}", modId, descriptor.type().getSimpleName(), side);
                handler.handle(context);
            } else {
                EngineLog.channel("Network").debug(
                        "[{}] {} has no PacketHandler, ignoring", modId, descriptor.type().getSimpleName());
            }
        } catch (Exception e) {
            EngineLog.channel("Network").warn(
                    "[{}] {} handler threw, ignoring: {}", modId, descriptor.type().getSimpleName(), e.toString());
        } finally {
            forgeContext.setPacketHandled(true);
        }
    }
}

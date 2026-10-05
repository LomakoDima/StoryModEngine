package com.dimalab.storymodengine.mixin.client.replay;

import com.dimalab.storymodengine.client.replay.ReplayHooks;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerReplayMixin {

    @Inject(method = "handleEntityEvent", at = @At("TAIL"))
    private void sme$recordEntityEvent(ClientboundEntityEventPacket packet, CallbackInfo ci) {
        ReplayHooks.entityEvent(packet);
    }

    @Inject(method = "handleAnimate", at = @At("TAIL"))
    private void sme$recordAnimate(ClientboundAnimatePacket packet, CallbackInfo ci) {
        ReplayHooks.animate(packet);
    }
}

package com.dimalab.storymodengine.common.model.attachment;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.capabilities.Capabilities;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class ModelAttachmentTracker {

    private ModelAttachmentTracker() {
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        sync(event.getTarget());
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        sync(event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        sync(event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        sync(event.getEntity());
    }

    private static void sync(Entity target) {
        ModelAttachment attachment = Capabilities.get(target, ModelAttachCapabilities.MODEL_ATTACHMENT);
        if (attachment != null && !attachment.modelName.isEmpty()) {
            ModelAttachCapabilities.MODEL_ATTACHMENT.sync(target);
        }
    }
}

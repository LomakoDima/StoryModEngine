package com.dimalab.storymodengine.client.vfx;

import com.dimalab.storymodengine.client.vfx.camera.VfxCameraShake;
import com.dimalab.storymodengine.common.StoryModEngine;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT)
public final class VfxObjectHooks {

    private VfxObjectHooks() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        VfxCameraShake.INSTANCE.update((float) event.getPartialTick());
        if (VfxCameraShake.INSTANCE.getYaw() == 0f
                && VfxCameraShake.INSTANCE.getPitch() == 0f
                && VfxCameraShake.INSTANCE.getRoll() == 0f) {
            return;
        }
        event.setYaw(event.getYaw() + VfxCameraShake.INSTANCE.getYaw());
        event.setPitch(event.getPitch() + VfxCameraShake.INSTANCE.getPitch());
        event.setRoll(event.getRoll() + VfxCameraShake.INSTANCE.getRoll());
    }

}

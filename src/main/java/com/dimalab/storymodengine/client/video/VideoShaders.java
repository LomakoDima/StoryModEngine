package com.dimalab.storymodengine.client.video;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class VideoShaders {

    private static ShaderInstance yuv;

    private VideoShaders() {
    }

    public static ShaderInstance yuv() {
        return yuv;
    }

    @SubscribeEvent
    public static void onRegisterShaders(RegisterShadersEvent event) {
        ResourceLocation id = new ResourceLocation(StoryModEngine.MODID, "sme_video_yuv");
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), id, DefaultVertexFormat.POSITION_TEX), loaded -> yuv = loaded);
        } catch (Exception e) {
            com.dimalab.storymodengine.common.logging.EngineLog.channel("Video")
                    .error("Shader " + id + " failed to load, video will not be displayed", e);
        }
    }
}

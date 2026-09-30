package com.dimalab.storymodengine.client.vfx.render;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class VfxBlurShader {

    private static final ResourceLocation LOCATION = new ResourceLocation(StoryModEngine.MODID, "sme_vfx_blur");
    private static final ResourceLocation COMPOSITE = new ResourceLocation(StoryModEngine.MODID, "sme_vfx_bloom");

    private static ShaderInstance instance;
    private static ShaderInstance composite;

    private VfxBlurShader() {
    }

    public static ShaderInstance get() {
        return instance;
    }

    public static ShaderInstance composite() {
        return composite;
    }

    public static boolean isAvailable() {
        return instance != null && composite != null;
    }

    @SubscribeEvent
    public static void onRegisterShaders(RegisterShadersEvent event) {
        try {
            ShaderInstance shader = new ShaderInstance(event.getResourceProvider(), LOCATION, DefaultVertexFormat.POSITION_TEX);
            event.registerShader(shader, loaded -> instance = loaded);
            ShaderInstance blend = new ShaderInstance(event.getResourceProvider(), COMPOSITE, DefaultVertexFormat.POSITION_TEX);
            event.registerShader(blend, loaded -> composite = loaded);
        } catch (IOException e) {
            com.dimalab.storymodengine.common.logging.EngineLog.channel("Vfx")
                    .error("Не удалось загрузить шейдер размытия " + LOCATION + ", свечение будет выключено", e);
        }
    }
}

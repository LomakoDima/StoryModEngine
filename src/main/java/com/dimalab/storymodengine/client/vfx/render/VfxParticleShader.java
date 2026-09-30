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
public final class VfxParticleShader {

    private static final ResourceLocation LOCATION = new ResourceLocation(StoryModEngine.MODID, "sme_vfx_particle");

    private static ShaderInstance instance;
    private static boolean failed;

    private VfxParticleShader() {
    }

    public static ShaderInstance get() {
        return instance;
    }

    public static boolean isAvailable() {
        return instance != null && !failed;
    }

    public static boolean usable() {
        return isAvailable() && !com.dimalab.storymodengine.client.model.IrisCompat.isShaderPackActive();
    }

    @SubscribeEvent
    public static void onRegisterShaders(RegisterShadersEvent event) {
        try {
            ShaderInstance shader = new ShaderInstance(event.getResourceProvider(), LOCATION, DefaultVertexFormat.PARTICLE);
            event.registerShader(shader, loaded -> instance = loaded);
        } catch (IOException e) {
            failed = true;
            com.dimalab.storymodengine.common.logging.EngineLog.channel("Vfx")
                    .error("Не удалось загрузить шейдер частиц " + LOCATION + ", мягкие края будут выключены", e);
        }
    }
}

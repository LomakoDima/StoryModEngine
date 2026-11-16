package com.dimalab.storymodengine.client.postfx;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PostFxShaders {

    private static final List<String> KEYS = List.of(
            "fill", "flash", "vignette", "grade", "chromatic", "distort", "radial", "blur", "blur_mix",
            "glitch", "tint", "grain", "scanlines", "pixelate", "invert", "letterbox", "dof", "depth");

    private static final Map<String, ShaderInstance> LOADED = new HashMap<>();

    private PostFxShaders() {
    }

    public static ShaderInstance get(String key) {
        return LOADED.get(key);
    }

    public static boolean ready() {
        return LOADED.size() == KEYS.size();
    }

    public static int loaded() {
        return LOADED.size();
    }

    @SubscribeEvent
    public static void onRegisterShaders(RegisterShadersEvent event) {
        for (String key : KEYS) {
            ResourceLocation id = new ResourceLocation(StoryModEngine.MODID, "sme_postfx_" + key);
            try {
                ShaderInstance shader = new ShaderInstance(event.getResourceProvider(), id, DefaultVertexFormat.POSITION_TEX);
                event.registerShader(shader, loaded -> LOADED.put(key, loaded));
            } catch (Exception e) {
                com.dimalab.storymodengine.common.logging.EngineLog.channel("PostFx")
                        .error("Shader " + id + " failed to load, the effect will be unavailable", e);
            }
        }
    }
}

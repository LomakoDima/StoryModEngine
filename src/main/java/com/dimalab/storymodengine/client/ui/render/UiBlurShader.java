package com.dimalab.storymodengine.client.ui.render;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.opengl.GL20;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * One axis of a separable gaussian blur, drawn as a full-target quad — see {@code UiBlur}.
 *
 * <p><b>Every UI shader's JSON carries vanilla's plain srcalpha/1-srcalpha blend node, whatever blend
 * the draw actually needs.</b> {@link ShaderInstance#apply()} replays that node through {@code
 * BlendMode}, which remembers the last mode in a static and skips re-applying an equal one. Vanilla
 * relies on that skip so the blend a render type sets up — the additive sun, the darkening HUD
 * vignette — survives the shader it draws with. A UI shader whose node differs leaves that static
 * pointing at a mode no vanilla shader equals, so every vanilla shader after it re-applies its own node
 * and flattens those blends: a framebuffer dump showed the sun as a black square and the vignette drawn
 * as an opaque black image over the whole world. The blend each UI draw really wants — disabled, for
 * this pass — is therefore set explicitly right after {@code apply()}.
 */
@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class UiBlurShader {

    private static final ResourceLocation LOCATION = new ResourceLocation(StoryModEngine.MODID, "sme_ui_blur");

    public static final int LOC_POSITION = 0;
    public static final int LOC_UV = 1;

    private static ShaderInstance instance;

    private UiBlurShader() {
    }

    @SubscribeEvent
    public static void onRegisterShaders(RegisterShadersEvent event) {
        try {
            ShaderInstance shader = new ShaderInstance(event.getResourceProvider(), LOCATION, DefaultVertexFormat.POSITION_TEX);
            event.registerShader(shader, loaded -> instance = verifyLinked(loaded));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load " + LOCATION, e);
        }
    }

    private static ShaderInstance verifyLinked(ShaderInstance shader) {
        int linked = GL20.glGetProgrami(shader.getId(), GL20.GL_LINK_STATUS);
        if (linked == 0) {
            EngineLog.channel("Ui").error("{} failed to link (program id {}) — blur and backdropBlur will be ignored. Check the log above for the GLSL linker's own message.",
                    LOCATION, shader.getId());
            return null;
        }
        return shader;
    }

    /** Null until {@link RegisterShadersEvent} has fired and the shader compiled and linked cleanly. */
    public static ShaderInstance get() {
        return instance;
    }
}

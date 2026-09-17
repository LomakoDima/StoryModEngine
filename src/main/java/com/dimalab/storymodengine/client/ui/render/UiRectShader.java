package com.dimalab.storymodengine.client.ui.render;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.opengl.GL20;

import java.io.IOException;
import java.io.UncheckedIOException;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class UiRectShader {

    private static final ResourceLocation LOCATION = new ResourceLocation(StoryModEngine.MODID, "sme_ui_rect");

    public static final int LOC_POSITION = 0;
    public static final int LOC_FILL_COLOR = 1;
    public static final int LOC_BORDER_COLOR = 2;
    public static final int LOC_GRADIENT_COLOR = 3;
    public static final int LOC_LOCAL_POS = 4;
    public static final int LOC_RECT_PARAMS = 5;
    public static final int LOC_GRADIENT_DIR = 6;
    public static final int LOC_SHADOW_BOX = 7;
    public static final int LOC_SHADOW_PARAMS = 8;

    public static final VertexFormat FORMAT = new VertexFormat(ImmutableMap.<String, VertexFormatElement>builder()
            .put("Position", new VertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.POSITION, 3))
            .put("FillColor", new VertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.COLOR, 4))
            .put("BorderColor", new VertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.UV, 4))
            .put("GradientColor", new VertexFormatElement(1, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.UV, 4))
            .put("LocalPos", new VertexFormatElement(2, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.UV, 2))
            .put("RectParams", new VertexFormatElement(3, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.UV, 4))
            .put("GradientDir", new VertexFormatElement(4, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.UV, 2))
            .put("ShadowBox", new VertexFormatElement(5, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.UV, 4))
            .put("ShadowParams", new VertexFormatElement(6, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.UV, 3))
            .build());

    private static ShaderInstance instance;

    private UiRectShader() {
    }

    @SubscribeEvent
    public static void onRegisterShaders(RegisterShadersEvent event) {
        try {
            ShaderInstance shader = new ShaderInstance(event.getResourceProvider(), LOCATION, FORMAT);
            event.registerShader(shader, loaded -> instance = verifyLinked(loaded));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load " + LOCATION, e);
        }
    }

    private static ShaderInstance verifyLinked(ShaderInstance shader) {
        int linked = GL20.glGetProgrami(shader.getId(), GL20.GL_LINK_STATUS);
        if (linked == 0) {
            EngineLog.channel("Ui").error("{} failed to link (program id {}) — falling back to the GuiGraphics UI path. Check the log above for the GLSL linker's own message.",
                    LOCATION, shader.getId());
            return null;
        }
        return shader;
    }

    public static ShaderInstance get() {
        return instance;
    }
}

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

/**
 * Draws textured, vertex-tinted quads for the UI — glyphs and images alike — with an optional
 * rounded-corner mask taken from the owning node's box. Pairs with {@code UiTexturedBatch}, which owns
 * the geometry.
 *
 * <p>The attribute layout matches {@code UiLayerShader}'s and follows the same rules as {@code
 * UiRectShader}: {@link ShaderInstance} binds attribute locations in the order the format declares its
 * elements, and every element past the first two is an indexed {@code UV} element because
 * {@code VertexFormatElement} rejects a second element of any other usage. Its JSON keeps vanilla's
 * blend node — see {@code UiBlurShader} for why.
 */
@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class UiTexturedShader {

    private static final ResourceLocation LOCATION = new ResourceLocation(StoryModEngine.MODID, "sme_ui_textured");

    public static final int LOC_POSITION = 0;
    public static final int LOC_COLOR = 1;
    public static final int LOC_UV = 2;
    /** Position relative to the mask box's centre, in the node's own (untransformed) space. */
    public static final int LOC_LOCAL_POS = 3;
    /** {@code (maskHalfWidth, maskHalfHeight, cornerRadius, unused)}. */
    public static final int LOC_RECT_PARAMS = 4;

    public static final VertexFormat FORMAT = new VertexFormat(ImmutableMap.<String, VertexFormatElement>builder()
            .put("Position", new VertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.POSITION, 3))
            .put("Color", new VertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.COLOR, 4))
            .put("UV0", new VertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.UV, 2))
            .put("LocalPos", new VertexFormatElement(1, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.UV, 2))
            .put("RectParams", new VertexFormatElement(2, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.UV, 4))
            .build());

    private static ShaderInstance instance;

    private UiTexturedShader() {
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
            EngineLog.channel("Ui").error("{} failed to link (program id {}) — falling back to the GuiGraphics text and image path. Check the log above for the GLSL linker's own message.",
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

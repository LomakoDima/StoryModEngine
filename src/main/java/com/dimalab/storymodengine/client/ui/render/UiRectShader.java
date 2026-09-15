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
 * The UI framework's own box shader — the first piece of the engine's move off {@code GuiGraphics} as
 * the primary draw API. {@code GuiGraphics} can only emit axis-aligned untextured quads at integer
 * coordinates, which rules out rounded corners, gradients, and anti-aliased edges outright; this
 * shader draws all three analytically from a signed distance field, so one batched draw call covers a
 * node's background, its border, its corner rounding and its gradient at once.
 *
 * <p><b>Why a custom {@link VertexFormat} rather than a {@code DefaultVertexFormat} constant:</b>
 * every per-rect parameter is a vertex attribute (not a uniform) so that unrelated nodes batch into a
 * single draw. {@link ShaderInstance}'s constructor binds attribute locations by walking {@link
 * VertexFormat#getElementAttributeNames()} in order and calling {@code glBindAttribLocation(program,
 * i++, name)} before linking — the same loop {@code InstancedShader} already documents relying on —
 * so declaration order here <em>is</em> the location numbering {@code UiRectBatch} binds against
 * (0..6, in the order below).
 *
 * <p>{@link VertexFormatElement}'s constructor rejects a second element of any usage except {@code
 * UV} ("Multiple vertex elements of the same type other than UVs are not supported"), which is why
 * everything past {@code Position}/{@code FillColor} is declared as an indexed {@code UV} element.
 * The usage only affects {@code VertexFormat}'s own {@code setupBufferState}, which this format never
 * goes through — {@code UiRectBatch} owns a real VAO and binds its attribute pointers itself — so the
 * usage tag is bookkeeping and the element <em>names</em> are what actually matter.
 */
@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class UiRectShader {

    private static final ResourceLocation LOCATION = new ResourceLocation(StoryModEngine.MODID, "sme_ui_rect");

    /** Screen-space quad corner; the node's own transform is already folded in on the CPU. */
    public static final int LOC_POSITION = 0;
    /** Fill colour, or the gradient's start colour when {@code GradientDir} is non-zero. */
    public static final int LOC_FILL_COLOR = 1;
    public static final int LOC_BORDER_COLOR = 2;
    /** The gradient's end colour; ignored unless {@code GradientDir} is non-zero. */
    public static final int LOC_GRADIENT_COLOR = 3;
    /** Corner position relative to the rect's own centre, in pixels — the SDF's input. */
    public static final int LOC_LOCAL_POS = 4;
    /** {@code (halfWidth, halfHeight, cornerRadius, borderWidth)}. */
    public static final int LOC_RECT_PARAMS = 5;
    /** Unit gradient direction, or {@code (0,0)} for a flat fill. */
    public static final int LOC_GRADIENT_DIR = 6;

    public static final VertexFormat FORMAT = new VertexFormat(ImmutableMap.<String, VertexFormatElement>builder()
            .put("Position", new VertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.POSITION, 3))
            .put("FillColor", new VertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.COLOR, 4))
            .put("BorderColor", new VertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.UV, 4))
            .put("GradientColor", new VertexFormatElement(1, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.UV, 4))
            .put("LocalPos", new VertexFormatElement(2, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.UV, 2))
            .put("RectParams", new VertexFormatElement(3, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.UV, 4))
            .put("GradientDir", new VertexFormatElement(4, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.UV, 2))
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

    /**
     * {@code ShaderInstance}'s constructor never throws on a link failure — {@code
     * ProgramManager.linkShader} only logs a warning and leaves the broken program installed. Without
     * this check a GLSL error would surface as a silently blank UI; with it, the renderer sees a null
     * shader and falls back to the old {@code GuiGraphics} path (see {@code SmeUiRenderer}) instead of
     * drawing nothing at all.
     */
    private static ShaderInstance verifyLinked(ShaderInstance shader) {
        int linked = GL20.glGetProgrami(shader.getId(), GL20.GL_LINK_STATUS);
        if (linked == 0) {
            EngineLog.channel("Ui").error("{} failed to link (program id {}) — falling back to the GuiGraphics UI path. Check the log above for the GLSL linker's own message.",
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

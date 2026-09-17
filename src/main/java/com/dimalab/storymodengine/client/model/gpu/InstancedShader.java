package com.dimalab.storymodengine.client.model.gpu;

import com.dimalab.storymodengine.client.model.ModelRenderTypes;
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

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class InstancedShader {

    private static final ResourceLocation LOCATION = new ResourceLocation(StoryModEngine.MODID, "gltf_entity_instanced");

    private static ShaderInstance instance;

    private static ShaderInstance override;

    private InstancedShader() {
    }

    public static void setActiveOverride(ShaderInstance shader) {
        override = shader;
        InstanceFlush.clearCache();
        ModelRenderTypes.clearCache();
    }

    public static void clearActiveOverride() {
        override = null;
        InstanceFlush.clearCache();
        ModelRenderTypes.clearCache();
    }

    public static boolean hasActiveOverride() {
        return override != null;
    }

    public static final class Layout {
        public static final ResourceLocation VERTEX_SOURCE = new ResourceLocation(StoryModEngine.MODID, "shaders/core/gltf_entity_instanced.vsh");

        public static final String ATTR_INSTANCE_MODEL_VIEW = "InstanceModelView";
        public static final String ATTR_INSTANCE_NORMAL_MATRIX = "InstanceNormalMatrix";
        public static final String ATTR_INSTANCE_OVERLAY = "InstanceOverlay";
        public static final String ATTR_INSTANCE_LIGHT = "InstanceLight";

        public static final int LOC_INSTANCE_MODEL_VIEW = 7;
        public static final int LOC_INSTANCE_NORMAL_MATRIX = 11;
        public static final int LOC_INSTANCE_OVERLAY = 14;
        public static final int LOC_INSTANCE_LIGHT = 15;

        private Layout() {
        }
    }

    @SubscribeEvent
    public static void onRegisterShaders(RegisterShadersEvent event) {
        try {
            ShaderInstance shader = new ShaderInstance(event.getResourceProvider(), LOCATION, DefaultVertexFormat.NEW_ENTITY);
            event.registerShader(shader, loaded -> instance = verifyLinked(loaded));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load " + LOCATION, e);
        }
    }

    private static ShaderInstance verifyLinked(ShaderInstance shader) {
        int linked = GL20.glGetProgrami(shader.getId(), GL20.GL_LINK_STATUS);
        if (linked == 0) {
            EngineLog.channel("Model").error("{} failed to link (program id {}) — instanced NPCs will not render. Check the log above for the GLSL linker's own message.",
                    LOCATION, shader.getId());
            return null;
        }
        return shader;
    }

    public static ShaderInstance get() {
        return override != null ? override : instance;
    }
}

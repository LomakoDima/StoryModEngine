package com.dimalab.storymodengine.client.model.gpu;

import com.dimalab.storymodengine.client.model.ModelRenderTypes;
import com.dimalab.storymodengine.client.model.pbr.PbrUniformBinder;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.model.Primitive;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.IdentityHashMap;
import java.util.Map;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class InstanceFlush {

    private static final Map<Primitive, InstanceBatchBuffers> BUFFERS = new IdentityHashMap<>();

    private InstanceFlush() {
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        flushPending();
    }

    public static void flushPending() {
        Map<Primitive, InstanceBatchCollector.Batch> batches = InstanceBatchCollector.drainAndClear();
        if (batches.isEmpty()) {
            return;
        }
        ShaderInstance shader = InstancedShader.get();
        if (shader == null) {
            return;
        }

        for (Map.Entry<Primitive, InstanceBatchCollector.Batch> entry : batches.entrySet()) {
            Primitive primitive = entry.getKey();
            InstanceBatchCollector.InstanceData instanceData = entry.getValue().data();
            ResourceLocation texture = entry.getValue().texture();

            InstanceBatchBuffers buffers = BUFFERS.computeIfAbsent(primitive, InstanceBatchBuffers::new);

            RenderType type = ModelRenderTypes.instancedEntityTriangles(texture, primitive.material());
            type.setupRenderState();
            ShaderUniforms.populate(shader);
            PbrUniformBinder.bindAfterApply(shader, primitive.material());
            buffers.draw(instanceData);
            shader.clear();
            type.clearRenderState();
        }
    }

    public static void clearCache() {
        for (InstanceBatchBuffers buffers : BUFFERS.values()) {
            buffers.destroy();
        }
        BUFFERS.clear();
    }
}

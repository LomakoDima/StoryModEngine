package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.client.model.gpu.BatchTangentBuffers;
import com.dimalab.storymodengine.client.model.gpu.BatchTangentCollector;
import com.dimalab.storymodengine.client.model.gpu.InstanceBatchCollector;
import com.dimalab.storymodengine.client.model.gpu.InstanceFlush;
import com.dimalab.storymodengine.client.model.pbr.PbrUniformBinder;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.model.ModelRegistry;
import com.dimalab.storymodengine.common.model.physics.ModelPhysics;
import com.dimalab.storymodengine.common.model.reload.ModelReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ModelReloadBootstrap {

    private ModelReloadBootstrap() {
    }

    @SubscribeEvent
    public static void onRegisterClientReloadListeners(RegisterClientReloadListenersEvent event) {
        ModelRegistry.onReset(() -> {
            ModelPhysics.clearCache();
            ModelTextureLoader.releaseAll();
            InstanceFlush.clearCache();
            InstanceBatchCollector.clearCache();
            BatchTangentBuffers.clearCache();
            BatchTangentCollector.clearCache();
            PbrUniformBinder.clearCache();
            LazyModelLoader.clearStates();
        });
        event.registerReloadListener(new ModelReloadListener());
    }
}

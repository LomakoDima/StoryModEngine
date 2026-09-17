package com.dimalab.storymodengine.common.model.reload;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.model.ModelRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.Set;

public final class ModelReloadListener extends SimplePreparableReloadListener<Set<ResourceLocation>> {

    private static final String DIRECTORY = "storymodengine/models";

    @Override
    protected Set<ResourceLocation> prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
        return Set.copyOf(resourceManager.listResources(DIRECTORY,
                loc -> loc.getPath().endsWith(".gltf") || loc.getPath().endsWith(".glb")).keySet());
    }

    @Override
    protected void apply(Set<ResourceLocation> knownIds, ResourceManager resourceManager, ProfilerFiller profiler) {
        ModelRegistry.reset();
        ModelRegistry.setKnownIds(knownIds);
        EngineLog.channel("Model").info("[reload] {} model(s) available, loaded on demand", knownIds.size());
    }
}

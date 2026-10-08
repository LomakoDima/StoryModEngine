package com.dimalab.storymodengine.common.scripting.reload;

import com.dimalab.storymodengine.common.scripting.SmeScripts;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.Map;

public final class SmeReloadListener extends SimplePreparableReloadListener<Map<ResourceLocation, String>> {

    @Override
    protected Map<ResourceLocation, String> prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
        return SmeScripts.read(resourceManager);
    }

    @Override
    protected void apply(Map<ResourceLocation, String> prepared, ResourceManager resourceManager, ProfilerFiller profiler) {
        SmeScripts.loadAll(prepared);
    }
}

package com.dimalab.storymodengine.mixin.client.runtime;

import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(ReloadableResourceManager.class)
public interface ReloadableResourceManagerAccessor {

    @Accessor("resources")
    CloseableResourceManager storymodengine$getResources();

    @Accessor("resources")
    void storymodengine$setResources(CloseableResourceManager resources);

    @Accessor("listeners")
    List<PreparableReloadListener> storymodengine$getListeners();
}

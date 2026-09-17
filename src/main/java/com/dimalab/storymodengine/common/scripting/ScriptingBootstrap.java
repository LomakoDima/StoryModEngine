package com.dimalab.storymodengine.common.scripting;

import com.dimalab.storymodengine.common.scripting.command.StoryCommandDiscovery;
import com.dimalab.storymodengine.common.scripting.example.DemoZones;
import com.dimalab.storymodengine.common.scripting.reload.SmeHotReloadWatcher;
import net.minecraftforge.fml.ModLoadingContext;

public final class ScriptingBootstrap {

    private ScriptingBootstrap() {
    }

    public static void init() {
        String modId = ModLoadingContext.get().getContainer().getModId();
        StoryCommandDiscovery.run(modId);
        SmeHotReloadWatcher.registerOnce();
        DemoZones.register();
    }
}

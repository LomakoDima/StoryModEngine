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
        com.dimalab.storymodengine.common.scripting.api.SmeBuiltins.bootstrap();
        com.dimalab.storymodengine.common.scripting.api.SmeApiDiscovery.run(modId);
        com.dimalab.storymodengine.common.dialogue.DialogueText.resolver(com.dimalab.storymodengine.common.scripting.api.SmeText::resolve);
        SmeHotReloadWatcher.registerOnce();
        DemoZones.register();
    }
}

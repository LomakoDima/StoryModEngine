package com.dimalab.storymodengine.common.dialogue;

import com.dimalab.storymodengine.common.dialogue.discovery.DialogueDiscovery;
import net.minecraftforge.fml.ModLoadingContext;

public final class DialogueBootstrap {

    private DialogueBootstrap() {
    }

    public static void init() {
        String modId = ModLoadingContext.get().getContainer().getModId();
        DialogueDiscovery.run(modId);
    }
}

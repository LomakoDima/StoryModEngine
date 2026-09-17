package com.dimalab.storymodengine.common.quest;

import com.dimalab.storymodengine.common.quest.discovery.QuestDiscovery;
import net.minecraftforge.fml.ModLoadingContext;

public final class QuestBootstrap {

    private QuestBootstrap() {
    }

    public static void init() {
        String modId = ModLoadingContext.get().getContainer().getModId();
        QuestDiscovery.run(modId);
    }
}

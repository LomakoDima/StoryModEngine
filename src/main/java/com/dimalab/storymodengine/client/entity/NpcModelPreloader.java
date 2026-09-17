package com.dimalab.storymodengine.client.entity;

import com.dimalab.storymodengine.client.model.LazyModelLoader;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT)
public final class NpcModelPreloader {

    private NpcModelPreloader() {
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide()) {
            return;
        }
        if (!(event.getEntity() instanceof NpcEntity npc)) {
            return;
        }
        String modelName = npc.modelName();
        if (!modelName.isEmpty()) {
            LazyModelLoader.requestByName(modelName);
        }
    }
}

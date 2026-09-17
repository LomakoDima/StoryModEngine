package com.dimalab.storymodengine.common.core;

import com.dimalab.storymodengine.common.capabilities.CapabilityBootstrap;
import com.dimalab.storymodengine.common.cinematic.CinematicBootstrap;
import com.dimalab.storymodengine.client.content.AutoParticleRegistration;
import com.dimalab.storymodengine.common.concurrent.ConcurrencyBootstrap;
import com.dimalab.storymodengine.common.content.ContentDiscovery;
import com.dimalab.storymodengine.common.dialogue.DialogueBootstrap;
import com.dimalab.storymodengine.common.entity.data.EntityDataSerializers;
import com.dimalab.storymodengine.common.event.EventBootstrap;
import com.dimalab.storymodengine.common.flow.FlowBootstrap;
import com.dimalab.storymodengine.common.flow.FlowState;
import com.dimalab.storymodengine.common.network.NetworkBootstrap;
import com.dimalab.storymodengine.common.quest.QuestBootstrap;
import com.dimalab.storymodengine.common.resource.ResourcePacks;
import com.dimalab.storymodengine.common.scripting.ScriptingBootstrap;
import com.dimalab.storymodengine.common.trigger.TriggerBootstrap;
import com.dimalab.storymodengine.common.ui.screens.ConfirmDialogHandlers;
import com.dimalab.storymodengine.client.ui.UiScreenDiscovery;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

public final class EngineBootstrap {

    private EngineBootstrap() {
    }

    public static void init(IEventBus modEventBus) {
        ConcurrencyBootstrap.init();
        ContentDiscovery.run(modEventBus);
        ResourcePacks.register(modEventBus);
        NetworkBootstrap.init(modEventBus);
        FlowState.registerSerializer();
        EntityDataSerializers.registerSerializer();
        CapabilityBootstrap.init(modEventBus);
        EventBootstrap.init();
        FlowBootstrap.init();
        CinematicBootstrap.init();
        DialogueBootstrap.init();
        QuestBootstrap.init();
        TriggerBootstrap.init();
        ScriptingBootstrap.init();
        ConfirmDialogHandlers.registerAll();

        if (FMLEnvironment.dist == Dist.CLIENT) {
            String modId = ModLoadingContext.get().getContainer().getModId();
            AutoParticleRegistration.register(modEventBus, modId);
            UiScreenDiscovery.run(modId);
        }
    }
}

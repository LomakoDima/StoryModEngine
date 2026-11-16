package com.dimalab.storymodengine.common.entity.npc.template;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.entity.npc.NpcTemplateSync;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class NpcTemplateLoader extends SimpleJsonResourceReloadListener {

    public NpcTemplateLoader() {
        super(new Gson(), NpcTemplates.FOLDER);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> resources, ResourceManager resourceManager, ProfilerFiller profiler) {
        List<NpcTemplate> loaded = new ArrayList<>();
        for (Map.Entry<ResourceLocation, JsonElement> entry : resources.entrySet()) {
            try {
                loaded.add(NpcTemplate.parse(entry.getKey(), entry.getValue().getAsJsonObject()));
            } catch (Exception e) {
                EngineLog.channel("Npc").warn("NPC template {} could not be parsed: {}", entry.getKey(), e.toString());
            }
        }
        NpcTemplates.replaceAll(loaded);
        EngineLog.channel("Npc").info("NPC templates: {}", loaded.size());
        NpcTemplateApplier.refreshAll(null);
        NpcTemplateSync.broadcast();
    }

    @Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
    public static final class Bootstrap {

        private Bootstrap() {
        }

        @SubscribeEvent
        public static void onAddReloadListeners(AddReloadListenerEvent event) {
            event.addListener(new NpcTemplateLoader());
        }
    }
}

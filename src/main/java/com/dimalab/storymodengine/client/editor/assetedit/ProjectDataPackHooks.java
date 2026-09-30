package com.dimalab.storymodengine.client.editor.assetedit;

import com.dimalab.storymodengine.common.StoryModEngine;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.nio.file.Files;
import java.nio.file.Path;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ProjectDataPackHooks {

    public static final String PACK_ID = StoryModEngine.MODID + ":project_data";

    private ProjectDataPackHooks() {
    }

    @SubscribeEvent
    public static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA) {
            return;
        }
        event.addRepositorySource(consumer -> {
            Path root = ProjectPack.INSTANCE.directory();
            if (!Files.exists(root.resolve("data"))) {
                return;
            }
            consumer.accept(Pack.create(
                    PACK_ID,
                    Component.literal(ProjectPack.NAME),
                    false,
                    packId -> new PathPackResources(packId, root, false),
                    new Pack.Info(
                            Component.literal("StoryModEngine: данные проекта"),
                            SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA),
                            SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES),
                            FeatureFlagSet.of(),
                            false),
                    PackType.SERVER_DATA,
                    Pack.Position.TOP,
                    false,
                    PackSource.DEFAULT));
        });
    }
}

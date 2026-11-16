package com.dimalab.storymodengine.common.cinematic.example;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.cinematic.CinematicManager;
import com.dimalab.storymodengine.common.cinematic.CutsceneCancelledEvent;
import com.dimalab.storymodengine.common.cinematic.CutsceneCompletedEvent;
import com.dimalab.storymodengine.common.cinematic.CutsceneDefinition;
import com.dimalab.storymodengine.common.cinematic.registry.CutsceneRegistry;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.dimalab.storymodengine.common.cinematic.CutsceneDefinition.pos;
import static com.dimalab.storymodengine.common.cinematic.CutsceneDefinition.rot;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class CutsceneDemoCommand {

    private static final ResourceLocation DEMO_ID = new ResourceLocation(StoryModEngine.MODID, "demo");
    private static final Map<UUID, Villager> SPAWNED_NPCS = new ConcurrentHashMap<>();

    private CutsceneDemoCommand() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        if (!com.dimalab.storymodengine.common.core.SmeDevCommands.enabled()) {
            return;
        }
        event.getDispatcher().register(com.dimalab.storymodengine.common.core.SmeCommandRoot.literal()
                .then(Commands.literal("cutscene")
                        .then(Commands.literal("demo").executes(CutsceneDemoCommand::demo))));
    }

    @com.dimalab.storymodengine.api.event.SubscribeEvent
    public static void onCutsceneFinished(CutsceneCompletedEvent event) {
        discardNpc(event.player().getUUID(), event.cutsceneId());
    }

    @com.dimalab.storymodengine.api.event.SubscribeEvent
    public static void onCutsceneFinished(CutsceneCancelledEvent event) {
        discardNpc(event.player().getUUID(), event.cutsceneId());
    }

    private static void discardNpc(UUID playerId, ResourceLocation cutsceneId) {
        if (!DEMO_ID.equals(cutsceneId)) {
            return;
        }
        Villager villager = SPAWNED_NPCS.remove(playerId);
        if (villager != null && villager.isAlive()) {
            villager.discard();
        }
    }

    private static int demo(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();

        Vec3 playerPos = player.position();
        Vec3 forward = player.getLookAngle();
        float playerYaw = player.getYRot();

        Vec3 npcPos = playerPos.add(forward.scale(6));
        Vec3 behindPlayer = playerPos.subtract(forward.scale(3)).add(0, 2.2, 0);
        Vec3 nearNpc = npcPos.subtract(forward.scale(2)).add(0, 1.7, 0);
        Vec3 secondShotPos = npcPos.add(forward.scale(2.5)).add(0, 1.8, 0);

        Villager villager = EntityType.VILLAGER.create(player.serverLevel());
        if (villager == null) {
            EngineLog.channel("Cinematic").error("Failed to spawn the demo NPC").toChat(player);
            return 0;
        }
        villager.setPos(npcPos.x, npcPos.y, npcPos.z);
        villager.setYRot(playerYaw);
        villager.setYHeadRot(playerYaw);
        villager.setNoAi(true);
        villager.setCustomName(Component.literal("Traveler"));
        villager.setCustomNameVisible(true);
        villager.setPersistenceRequired();
        player.serverLevel().addFreshEntity(villager);

        CutsceneDefinition definition = CutsceneDefinition.define(DEMO_ID)
                .duration(200)
                .shot(0, 100, camera -> camera
                        .position(0, pos(behindPlayer.x, behindPlayer.y, behindPlayer.z))
                        .position(40, pos(nearNpc.x, nearNpc.y, nearNpc.z))
                        .rotation(0, rot(playerYaw, 5))
                        .fov(40, 60f))
                .shot(100, 100, camera -> camera
                        .position(100, pos(secondShotPos.x, secondShotPos.y, secondShotPos.z))
                        .rotation(100, rot(playerYaw + 180, 0)))
                .actor("npc", actor -> actor
                        .rotation(50, rot(playerYaw, 0))
                        .rotation(65, rot(playerYaw + 180, 0)))
                .sound(60, SoundEvents.VILLAGER_AMBIENT, 1.0f, 1.0f)
                .subtitle("You're finally here.", 70, 30)
                .subtitle("We need to talk.", 140, 40)
                .build();

        CutsceneRegistry.register(definition);
        CinematicManager.play(player, definition, Map.of("npc", villager.getId()));
        SPAWNED_NPCS.put(player.getUUID(), villager);
        EngineLog.channel("Cinematic").success("Cutscene demo started.").toChat(player);
        return 1;
    }
}

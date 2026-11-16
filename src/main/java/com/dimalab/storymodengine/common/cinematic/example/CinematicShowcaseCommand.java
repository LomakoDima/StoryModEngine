package com.dimalab.storymodengine.common.cinematic.example;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.cinematic.CinematicManager;
import com.dimalab.storymodengine.common.cinematic.CutsceneCancelledEvent;
import com.dimalab.storymodengine.common.cinematic.CutsceneCompletedEvent;
import com.dimalab.storymodengine.common.cinematic.CutsceneDefinition;
import com.dimalab.storymodengine.common.cinematic.Shot;
import com.dimalab.storymodengine.common.cinematic.binding.LookAt;
import com.dimalab.storymodengine.common.cinematic.registry.CutsceneRegistry;
import com.dimalab.storymodengine.common.cinematic.state.Subtitle;
import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.FlowManager;
import com.dimalab.storymodengine.common.flow.registry.FlowRegistry;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.dimalab.storymodengine.common.cinematic.CutsceneDefinition.pos;
import static com.dimalab.storymodengine.common.cinematic.CutsceneDefinition.rot;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class CinematicShowcaseCommand {

    private static final ResourceLocation SHOWCASE_ID = id("showcase");
    private static final ResourceLocation SHOWCASE_FLOW_ID = id("showcase_flow");
    private static final Map<UUID, Villager> SPAWNED_NPCS = new ConcurrentHashMap<>();

    private CinematicShowcaseCommand() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        if (!com.dimalab.storymodengine.common.core.SmeDevCommands.enabled()) {
            return;
        }
        event.getDispatcher().register(com.dimalab.storymodengine.common.core.SmeCommandRoot.literal()
                .then(Commands.literal("cinematic")
                        .then(Commands.literal("showcase").executes(CinematicShowcaseCommand::showcase))));
    }

    @com.dimalab.storymodengine.api.event.SubscribeEvent
    public static void onShowcaseFinished(CutsceneCompletedEvent event) {
        discardNpc(event.player().getUUID(), event.cutsceneId());
    }

    @com.dimalab.storymodengine.api.event.SubscribeEvent
    public static void onShowcaseFinished(CutsceneCancelledEvent event) {
        discardNpc(event.player().getUUID(), event.cutsceneId());
    }

    private static void discardNpc(UUID playerId, ResourceLocation cutsceneId) {
        if (!SHOWCASE_ID.equals(cutsceneId)) {
            return;
        }
        Villager villager = SPAWNED_NPCS.remove(playerId);
        if (villager != null && villager.isAlive()) {
            villager.discard();
        }
    }

    @com.dimalab.storymodengine.api.event.SubscribeEvent
    public static void onShowcaseSignal(ShowcaseSignalEvent event) {
        ServerPlayer player = event.player();
        EngineLog.channel("Cinematic").success("EventTrack fired: a signal in the dark.").toChat(player);
        player.serverLevel().sendParticles(ParticleTypes.END_ROD,
                player.getX(), player.getY() + 1.5, player.getZ(), 30, 0.5, 0.5, 0.5, 0.05);
    }

    private static int showcase(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        ServerLevel level = player.serverLevel();

        Vec3 playerPos = player.position();
        Vec3 forward = player.getLookAngle();
        Vec3 side = new Vec3(forward.z, 0, -forward.x);
        float baseYaw = player.getYRot();

        Vec3 npcPos = playerPos.add(forward.scale(8));
        Vec3 npcMovedPos = npcPos.add(side.scale(1.5));

        Villager villager = EntityType.VILLAGER.create(level);
        if (villager == null) {
            EngineLog.channel("Cinematic").error("Failed to spawn the showcase NPC").toChat(player);
            return 0;
        }
        villager.setPos(npcPos.x, npcPos.y, npcPos.z);
        villager.setYRot(baseYaw + 180);
        villager.setYHeadRot(baseYaw + 180);
        villager.setNoAi(true);
        villager.setCustomName(Component.literal("Elder Maren"));
        villager.setCustomNameVisible(true);
        villager.setPersistenceRequired();
        level.addFreshEntity(villager);

        Vec3 wideStart = playerPos.subtract(forward.scale(4)).add(0, 3.2, 0);
        Vec3 wideEnd = playerPos.subtract(forward.scale(1)).add(0, 2.2, 0);

        Vec3 arcStart = npcPos.subtract(side.scale(4)).add(0, 2.4, 0);
        Vec3 arcEnd = npcPos.add(side.scale(2)).subtract(forward.scale(2)).add(0, 2.0, 0);

        Vec3 closeUp = npcPos.subtract(forward.scale(2.2)).add(0, 1.7, 0);
        float closeUpYaw = yawTowards(closeUp, npcPos.add(0, 1.6, 0));

        int duration = 300;
        CutsceneDefinition definition = CutsceneDefinition.define(SHOWCASE_ID)
                .duration(duration)
                .skipPolicy(com.dimalab.storymodengine.api.cinematic.SkipPolicy.SKIPPABLE)
                .fade(0, 20, 0x000000, 1f, 0f)
                .fade(280, 20, 0x000000, 0f, 1f)
                .shot(0, 110, camera -> camera
                        .position(0, pos(wideStart.x, wideStart.y, wideStart.z))
                        .position(100, pos(wideEnd.x, wideEnd.y, wideEnd.z))
                        .rotation(0, rot(baseYaw, 5))
                        .roll(0, 0f)
                        .roll(30, 14f)
                        .roll(65, 0f)
                        .fov(0, 75f)
                        .fov(100, 60f))
                .shot(110, 90, Shot.Transition.CROSSFADE, 20, camera -> camera
                        .position(110, pos(arcStart.x, arcStart.y, arcStart.z))
                        .position(190, pos(arcEnd.x, arcEnd.y, arcEnd.z))
                        .rotation(110, rot(baseYaw, 0))
                        .lookAt(LookAt.entity("npc"))
                        .fov(110, 60f))
                .shot(200, 100, camera -> camera
                        .position(200, pos(closeUp.x, closeUp.y, closeUp.z))
                        .rotation(200, rot(closeUpYaw, 6))
                        .fov(200, 50f)
                        .fov(280, 38f))
                .actor("npc", actor -> actor
                        .rotation(20, rot(yawTowards(npcPos, playerPos), 0))
                        .position(230, pos(npcMovedPos.x, npcMovedPos.y, npcMovedPos.z))
                        .rotation(230, rot(closeUpYaw + 180, 0)))
                .sound(130, SoundEvents.VILLAGER_AMBIENT, 1f, 1f, new Vector3f((float) npcPos.x, (float) npcPos.y, (float) npcPos.z))
                .subtitle("The old paths remember those who walk them.", 15, 70, null, 10, 10, 0xFFFFFF, Subtitle.Position.BOTTOM)
                .subtitle("A traveler returns.", 120, 60, "Elder Maren", 8, 8, 0xFFD27F, Subtitle.Position.BOTTOM)
                .subtitle("Something stirs beyond the tree line.", 210, 60, null, 8, 8, 0xFFFFFF, Subtitle.Position.TOP)
                .marker("reveal", 110)
                .event(150, () -> new ShowcaseSignalEvent(player))
                .build();

        CutsceneRegistry.register(definition);

        Flow flow = Flow.sequence(
                Flow.action(ctx -> CinematicManager.play(ctx.player(), definition, Map.of("npc", villager.getId()))),
                Flow.waitForEvent(CutsceneCompletedEvent.class,
                        (ctx, evt) -> evt.cutsceneId().equals(definition.id()) && evt.player().equals(ctx.player())),
                Flow.action(ctx -> EngineLog.channel("Cinematic")
                        .success("Showcase complete — Flow resumed via CutsceneCompletedEvent.")
                        .toChat(ctx.player())));
        FlowRegistry.register(SHOWCASE_FLOW_ID, flow);
        FlowManager.start(SHOWCASE_FLOW_ID, player);
        SPAWNED_NPCS.put(player.getUUID(), villager);

        EngineLog.channel("Cinematic").success("Showcase started. Try: /sme cutscene pause|resume|seek <ticks>|jumpto reveal|speed <x>|skip")
                .toChat(player);
        return 1;
    }

    private static float yawTowards(Vec3 from, Vec3 to) {
        Vec3 direction = to.subtract(from);
        return (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(StoryModEngine.MODID, path);
    }
}

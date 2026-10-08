package com.dimalab.storymodengine.client.replay;

import com.dimalab.storymodengine.client.dialogue.DialogueContinueKeyMapping;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ReplayEvents {

    public static final KeyMapping RECORD = new KeyMapping(
            "key.storymodengine.replay_record", InputConstants.Type.KEYSYM, InputConstants.KEY_F9, DialogueContinueKeyMapping.CATEGORY);
    public static final KeyMapping VIEW_CAMERA = new KeyMapping(
            "key.storymodengine.replay_camera", InputConstants.Type.KEYSYM, InputConstants.KEY_V, DialogueContinueKeyMapping.CATEGORY);
    public static final KeyMapping VIEW_TARGET = new KeyMapping(
            "key.storymodengine.replay_target", InputConstants.Type.KEYSYM, InputConstants.KEY_B, DialogueContinueKeyMapping.CATEGORY);
    public static final KeyMapping VIEW_PAUSE = new KeyMapping(
            "key.storymodengine.replay_pause", InputConstants.Type.KEYSYM, InputConstants.KEY_K, DialogueContinueKeyMapping.CATEGORY);
    public static final KeyMapping VIEW_BACK = new KeyMapping(
            "key.storymodengine.replay_back", InputConstants.Type.KEYSYM, InputConstants.KEY_LEFT, DialogueContinueKeyMapping.CATEGORY);
    public static final KeyMapping VIEW_FORWARD = new KeyMapping(
            "key.storymodengine.replay_forward", InputConstants.Type.KEYSYM, InputConstants.KEY_RIGHT, DialogueContinueKeyMapping.CATEGORY);
    public static final KeyMapping VIEW_STOP = new KeyMapping(
            "key.storymodengine.replay_stop", InputConstants.Type.KEYSYM, InputConstants.KEY_F10, DialogueContinueKeyMapping.CATEGORY);

    private ReplayEvents() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            ReplayViewer.INSTANCE.beforeTick();
            TakePlayback.tickStartAll();
            return;
        }
        while (RECORD.consumeClick()) {
            if (ReplayRecordFlow.INSTANCE.getCountdownLeft() > 0) {
                ReplayRecordFlow.INSTANCE.cancelCountdown();
                reply("Запись отменена");
            } else {
                reply(ReplayRecorder.INSTANCE.toggle());
            }
        }
        boolean viewing = ReplayViewer.INSTANCE.getActive();
        while (VIEW_CAMERA.consumeClick()) {
            if (viewing) ReplayViewer.INSTANCE.cycleCamera();
        }
        while (VIEW_TARGET.consumeClick()) {
            if (viewing) ReplayViewer.INSTANCE.nextTarget();
        }
        while (VIEW_PAUSE.consumeClick()) {
            if (viewing) ReplayViewer.INSTANCE.togglePause();
        }
        while (VIEW_BACK.consumeClick()) {
            if (viewing) ReplayViewer.INSTANCE.skip(-5.0);
        }
        while (VIEW_FORWARD.consumeClick()) {
            if (viewing) ReplayViewer.INSTANCE.skip(5.0);
        }
        while (VIEW_STOP.consumeClick()) {
            if (viewing) reply(ReplayViewer.INSTANCE.stop());
        }
        ReplayRecordFlow.INSTANCE.tick();
        ReplayRecorder.INSTANCE.tick();
        ReplayHud.INSTANCE.update();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onClientTickLate(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            TakePlayback.tickEndAll();
        }
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            ReplayViewer.INSTANCE.onRenderFrame(event.renderTickTime);
        }
        if (event.phase == TickEvent.Phase.END) {
            ReplayRecorder.INSTANCE.captureThumbnail();
        }
    }

    @SubscribeEvent
    public static void onRenderLiving(RenderLivingEvent.Pre<?, ?> event) {
        if (TakePlayback.Companion.hideLive(event.getEntity()) || ReplayCamera.INSTANCE.hidesPuppet(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onMovementInput(net.minecraftforge.client.event.MovementInputUpdateEvent event) {
        ReplayViewer.INSTANCE.captureInput(event.getInput());
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ReplayRecorder.INSTANCE.clear();
        ReplayViewer.INSTANCE.stop(false);
        TakePlayback.closeAll();
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("sme")
                .then(Commands.literal("replay")
                        .then(Commands.literal("record")
                                .then(Commands.literal("start")
                                        .executes(context -> start(ReplayRecorder.DEFAULT_RADIUS))
                                        .then(Commands.argument("radius", DoubleArgumentType.doubleArg(8.0, 256.0))
                                                .executes(context -> start(DoubleArgumentType.getDouble(context, "radius")))))
                                .then(Commands.literal("stop")
                                        .executes(context -> {
                                            reply(ReplayRecorder.INSTANCE.stop(null, true));
                                            return 1;
                                        })
                                        .then(Commands.argument("name", StringArgumentType.word())
                                                .executes(context -> {
                                                    reply(ReplayRecorder.INSTANCE.stop(StringArgumentType.getString(context, "name"), true));
                                                    return 1;
                                                })))
                                .then(Commands.literal("cancel").executes(context -> {
                                    reply(ReplayRecorder.INSTANCE.stop(null, false));
                                    return 1;
                                })))
                        .then(Commands.literal("list").executes(context -> list()))
                        .then(Commands.literal("play")
                                .then(Commands.argument("take", StringArgumentType.greedyString())
                                        .executes(context -> play(context, false))))
                        .then(Commands.literal("loop")
                                .then(Commands.argument("take", StringArgumentType.greedyString())
                                        .executes(context -> play(context, true))))
                        .then(Commands.literal("pause").executes(context -> {
                            ReplayViewer.INSTANCE.setPaused(!ReplayViewer.INSTANCE.getPaused());
                            return 1;
                        }))
                        .then(Commands.literal("seek")
                                .then(Commands.argument("seconds", DoubleArgumentType.doubleArg(0.0))
                                        .executes(context -> {
                                            ReplayViewer.INSTANCE.seek(DoubleArgumentType.getDouble(context, "seconds"));
                                            return 1;
                                        })))
                        .then(Commands.literal("stop").executes(context -> {
                            reply(ReplayViewer.INSTANCE.stop());
                            return 1;
                        }))
                        .then(Commands.literal("stats").executes(context -> {
                            reply("Воспроизведений: " + TakePlayback.activeCount() + ", кукол: " + TakePlayback.puppetCount()
                                    + ", запись: " + (ReplayRecorder.getActive() ? "идёт" : "нет"));
                            return 1;
                        }))));
    }

    private static int start(double radius) {
        String error = ReplayRecorder.INSTANCE.start(radius, null);
        reply(error == null ? "Запись дубля начата (F9 или /sme replay record stop [имя] — остановить)" : "Не удалось начать запись: " + error);
        return error == null ? 1 : 0;
    }

    private static int list() {
        List<ResourceLocation> ids = TakeLibrary.INSTANCE.ids();
        if (ids.isEmpty()) {
            reply("Дублей пока нет — запишите: /sme replay record start или F9");
            return 1;
        }
        for (ResourceLocation id : ids) {
            var summary = TakeLibrary.INSTANCE.summary(id);
            String detail = summary == null ? "не читается: " + TakeLibrary.INSTANCE.summaryError(id)
                    : ReplayRecorder.INSTANCE.format(summary.header.durationTicks) + ", актёров " + summary.actors.size();
            reply(id + " — " + detail);
        }
        return 1;
    }

    private static int play(CommandContext<CommandSourceStack> context, boolean loop) {
        ResourceLocation id = TakeLibrary.parse(StringArgumentType.getString(context, "take"));
        if (id == null) {
            reply("Не понял имя дубля");
            return 0;
        }
        reply(ReplayViewer.INSTANCE.play(id, loop));
        return 1;
    }

    private static void reply(String message) {
        var player = Minecraft.getInstance().player;
        if (player != null) {
            player.displayClientMessage(Component.literal(message), false);
        }
    }

    @Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Lifecycle {

        private Lifecycle() {
        }

        @SubscribeEvent
        public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
            event.register(RECORD);
            event.register(VIEW_CAMERA);
            event.register(VIEW_TARGET);
            event.register(VIEW_PAUSE);
            event.register(VIEW_BACK);
            event.register(VIEW_FORWARD);
            event.register(VIEW_STOP);
        }

        @SubscribeEvent
        public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> TakeLibrary.INSTANCE.invalidateAll());
        }
    }
}

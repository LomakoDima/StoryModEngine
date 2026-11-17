package com.dimalab.storymodengine.client.video;

import com.dimalab.storymodengine.client.video.backend.FfmpegRuntime;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.concurrent.CompletableFuture;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class VideoHooks {

    private VideoHooks() {
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            VideoPlayers.INSTANCE.frame();
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            ActorVideo.sweep();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        VideoOverlay.INSTANCE.draw(event.getGuiGraphics());
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        VideoOverlay.INSTANCE.hide();
        ActorVideo.clear();
        CutsceneVideo.clear();
        VideoPlayers.INSTANCE.closeAll(true);
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("sme")
                .then(Commands.literal("video")
                        .executes(context -> status())
                        .then(Commands.literal("stats").executes(context -> status()))
                        .then(Commands.literal("info")
                                .then(Commands.argument("source", StringArgumentType.greedyString())
                                        .executes(VideoHooks::info)))
                        .then(Commands.literal("play")
                                .then(Commands.argument("source", StringArgumentType.greedyString())
                                        .executes(VideoHooks::play)))
                        .then(Commands.literal("stop").executes(context -> {
                            VideoOverlay.INSTANCE.hide();
                            reply("Видео остановлено");
                            return 1;
                        }))
                        .then(Commands.literal("pause").executes(context -> {
                            VideoPlayer player = VideoOverlay.INSTANCE.current();
                            if (player != null) player.toggle();
                            return 1;
                        }))
                        .then(Commands.literal("seek")
                                .then(Commands.argument("seconds", DoubleArgumentType.doubleArg(0.0))
                                        .executes(context -> {
                                            VideoPlayer player = VideoOverlay.INSTANCE.current();
                                            if (player != null) player.seek(DoubleArgumentType.getDouble(context, "seconds"));
                                            return 1;
                                        })))
                        .then(Commands.literal("speed")
                                .then(Commands.argument("value", DoubleArgumentType.doubleArg(VideoPlayer.MIN_SPEED, VideoPlayer.MAX_SPEED))
                                        .executes(context -> {
                                            VideoPlayer player = VideoOverlay.INSTANCE.current();
                                            if (player != null) player.setSpeed(DoubleArgumentType.getDouble(context, "value"));
                                            return 1;
                                        })))
                        .then(Commands.literal("loop").executes(context -> {
                            VideoPlayer player = VideoOverlay.INSTANCE.current();
                            if (player != null) {
                                player.setLoop(!player.getLoop());
                                reply("Повтор: " + (player.getLoop() ? "вкл" : "выкл"));
                            }
                            return 1;
                        }))));
    }

    private static int status() {
        for (String line : VideoPlayers.INSTANCE.status()) {
            reply(line);
        }
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> context) {
        VideoSource source = VideoSource.Companion.parse(StringArgumentType.getString(context, "source"));
        if (source == null) {
            reply("Не понял источник: укажите ресурс (ns:videos/x.mp4) или полный путь к файлу");
            return 0;
        }
        reply("Читаю " + source.getLabel() + "…");
        CompletableFuture.supplyAsync(() -> {
            MediaBackend backend = MediaBackends.INSTANCE.primary();
            if (backend == null) throw new MediaException(MediaBackends.INSTANCE.status());
            ResolvedSource resolved = VideoSources.INSTANCE.resolve(source);
            return backend.probe(resolved, source.getLabel());
        }, com.dimalab.storymodengine.client.EditorBackground.EXECUTOR).whenComplete((media, error) -> Minecraft.getInstance().execute(() -> {
            if (error != null) {
                Throwable cause = error.getCause() != null ? error.getCause() : error;
                reply("Не удалось прочитать видео: " + cause.getMessage());
                return;
            }
            reply(source.getLabel() + ": " + media.summary());
            VideoTrackInfo video = media.getVideo();
            if (video != null) {
                reply("  видео: " + video.getCodecName() + (video.getProfile() != null ? " " + video.getProfile() : "") + ", " + video.getPixelFormat()
                        + ", " + video.getColorSpace() + ", поворот " + video.getRotation() + "°, " + MediaInfo.Companion.formatBitRate(video.getBitRate()));
            }
            AudioTrackInfo audio = media.getAudio();
            if (audio != null) {
                reply("  звук: " + audio.getCodecName() + (audio.getProfile() != null ? " " + audio.getProfile() : "") + ", " + audio.getSampleRate()
                        + " Гц, " + audio.getLayout() + ", " + MediaInfo.Companion.formatBitRate(audio.getBitRate()));
            }
        }));
        return 1;
    }

    private static int play(CommandContext<CommandSourceStack> context) {
        VideoSource source = VideoSource.Companion.parse(StringArgumentType.getString(context, "source"));
        if (source == null) {
            reply("Не понял источник: укажите ресурс (ns:videos/x.mp4) или полный путь к файлу");
            return 0;
        }
        VideoOverlay.INSTANCE.show(source);
        reply("Играет " + source.getLabel() + " — /sme video stop, pause, seek <с>, speed <×>, loop");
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
        public static void onClientSetup(FMLClientSetupEvent event) {
            FfmpegRuntime.INSTANCE.preloadIfInstalled();
        }

        @SubscribeEvent
        public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> VideoSources.INSTANCE.invalidate());
        }
    }
}

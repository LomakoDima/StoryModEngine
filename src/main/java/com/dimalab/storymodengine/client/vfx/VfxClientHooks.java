package com.dimalab.storymodengine.client.vfx;

import com.dimalab.storymodengine.client.vfx.compile.VfxRegistry;
import com.dimalab.storymodengine.client.vfx.debug.VfxBenchmark;
import com.dimalab.storymodengine.client.vfx.debug.VfxDebug;
import com.dimalab.storymodengine.client.vfx.debug.VfxStats;
import com.dimalab.storymodengine.client.model.ModelPoses;
import com.dimalab.storymodengine.client.vfx.preview.VfxPreview;
import com.dimalab.storymodengine.client.vfx.render.VfxMeshPass;
import com.dimalab.storymodengine.client.vfx.render.VfxRenderPass;
import com.dimalab.storymodengine.client.vfx.sim.VfxSimulator;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.vfx.VfxParams;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class VfxClientHooks {

    private VfxClientHooks() {
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            VfxSimulator.INSTANCE.frame();
            VfxPreview.INSTANCE.frame();
            VfxBenchmark.INSTANCE.frame();
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            ActorVfx.sweep();
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            VfxMeshPass.INSTANCE.render(event.getPoseStack(), event.getCamera());
            return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            VfxRenderPass.INSTANCE.render(event.getPoseStack(), event.getCamera(), event.getFrustum());
            VfxDebug.INSTANCE.drawBounds(event.getPoseStack(), event.getCamera());
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        VfxDebug.INSTANCE.drawOverlay(event.getGuiGraphics());
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        VfxBenchmark.INSTANCE.stop(false);
        ActorVfx.clear();
        VfxPreview.INSTANCE.close();
        VfxEngine.INSTANCE.clear();
        VfxWind.INSTANCE.reset();
        ModelPoses.clear();
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("sme")
                .then(Commands.literal("vfx")
                        .then(Commands.literal("stats").executes(VfxClientHooks::stats))
                        .then(Commands.literal("debug").executes(context -> {
                            boolean on = VfxDebug.INSTANCE.toggle();
                            reply(context, "VFX debug " + (on ? "on" : "off"));
                            return 1;
                        }))
                        .then(Commands.literal("list").executes(VfxClientHooks::list))
                        .then(Commands.literal("bench")
                                .then(Commands.literal("stop").executes(context -> {
                                    VfxBenchmark.INSTANCE.stop(true);
                                    return 1;
                                }))
                                .then(Commands.literal("all")
                                        .executes(context -> benchAll(1, 4))
                                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 400))
                                                .executes(context -> benchAll(IntegerArgumentType.getInteger(context, "count"), 4))
                                                .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 60))
                                                        .executes(context -> benchAll(IntegerArgumentType.getInteger(context, "count"), IntegerArgumentType.getInteger(context, "seconds"))))))
                                .then(Commands.argument("effect", ResourceLocationArgument.id())
                                        .executes(context -> bench(context, 10, 5))
                                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 400))
                                                .executes(context -> bench(context, IntegerArgumentType.getInteger(context, "count"), 5))
                                                .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 60))
                                                        .executes(context -> bench(context, IntegerArgumentType.getInteger(context, "count"), IntegerArgumentType.getInteger(context, "seconds")))))))
                        .then(Commands.literal("clearlocal").executes(context -> {
                            VfxEngine.INSTANCE.clear();
                            reply(context, "All client VFX cleared");
                            return 1;
                        }))
                        .then(Commands.literal("budget")
                                .then(Commands.argument("particles", IntegerArgumentType.integer(100, 500_000))
                                        .executes(context -> {
                                            VfxSimulator.INSTANCE.setMaxParticles(IntegerArgumentType.getInteger(context, "particles"));
                                            reply(context, "VFX particle budget: " + VfxSimulator.INSTANCE.getMaxParticles());
                                            return 1;
                                        })))
                        .then(Commands.literal("local")
                                .then(Commands.argument("effect", ResourceLocationArgument.id())
                                        .executes(context -> local(context, ""))
                                        .then(Commands.argument("params", StringArgumentType.greedyString())
                                                .executes(context -> local(context, StringArgumentType.getString(context, "params"))))))));
    }

    private static int local(CommandContext<CommandSourceStack> context, String params) {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return 0;
        }
        ResourceLocation id = context.getArgument("effect", ResourceLocation.class);
        Map<String, Double> parsed;
        try {
            parsed = VfxParams.parse(params);
        } catch (IllegalArgumentException e) {
            reply(context, e.getMessage());
            return 0;
        }
        var look = player.getLookAngle();
        EffectHandle handle = VfxEngine.play(id, player.getX() + look.x * 3, player.getY(), player.getZ() + look.z * 3, parsed);
        reply(context, handle.isAlive() ? "Playing " + id + " locally" : "Unknown VFX " + id);
        return 1;
    }

    private static int benchAll(int count, int seconds) {
        java.util.List<ResourceLocation> ids = new java.util.ArrayList<>(VfxRegistry.INSTANCE.ids());
        ids.removeIf(id -> id.getPath().equals("stress"));
        ids.sort(java.util.Comparator.comparing(ResourceLocation::toString));
        VfxBenchmark.INSTANCE.start(ids, count, seconds);
        return 1;
    }

    private static int bench(CommandContext<CommandSourceStack> context, int count, int seconds) {
        ResourceLocation id = context.getArgument("effect", ResourceLocation.class);
        VfxBenchmark.INSTANCE.start(java.util.List.of(id), count, seconds);
        return 1;
    }

    private static int stats(CommandContext<CommandSourceStack> context) {
        for (String line : VfxStats.INSTANCE.lines()) {
            reply(context, line);
        }
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        reply(context, "VFX effects: " + VfxRegistry.INSTANCE.count());
        for (ResourceLocation id : VfxRegistry.INSTANCE.ids()) {
            reply(context, "  " + id);
        }
        for (Map.Entry<ResourceLocation, String> error : VfxRegistry.INSTANCE.errors().entrySet()) {
            reply(context, "  ✖ " + error.getValue());
        }
        return 1;
    }

    private static void reply(CommandContext<CommandSourceStack> context, String message) {
        var player = Minecraft.getInstance().player;
        if (player != null) {
            player.displayClientMessage(Component.literal(message), false);
        }
    }

    @Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {

        private Registration() {
        }

        @SubscribeEvent
        public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener(VfxRegistry.INSTANCE);
        }
    }
}

package com.dimalab.storymodengine.client.gpu;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class GpuCommands {

    private GpuCommands() {
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        SmeGpuCaps.ensureDetected();
        if (SmeGpuCaps.computeSupported()) GpuDispatch.frame();
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("sme")
                .then(Commands.literal("gpu")
                        .executes(GpuCommands::status)
                        .then(Commands.literal("compute")
                                .then(Commands.literal("auto").executes(context -> setCompute(context, GpuConfig.Compute.AUTO)))
                                .then(Commands.literal("on").executes(context -> setCompute(context, GpuConfig.Compute.AUTO)))
                                .then(Commands.literal("off").executes(context -> setCompute(context, GpuConfig.Compute.OFF))))
                        .then(Commands.literal("vfx")
                                .then(Commands.literal("auto").executes(context -> setVfx(context, GpuConfig.Vfx.AUTO)))
                                .then(Commands.literal("cpu").executes(context -> setVfx(context, GpuConfig.Vfx.CPU))))
                        .then(Commands.literal("skinning")
                                .then(Commands.literal("auto").executes(context -> setSkinning(context, GpuConfig.Skinning.AUTO)))
                                .then(Commands.literal("compute").executes(context -> setSkinning(context, GpuConfig.Skinning.COMPUTE)))
                                .then(Commands.literal("tf").executes(context -> setSkinning(context, GpuConfig.Skinning.TRANSFORM_FEEDBACK))))
                        .then(Commands.literal("reload").executes(context -> {
                            Minecraft.getInstance().execute(ComputeProgram::invalidateAll);
                            reply("Compute-программы будут пересобраны");
                            return 1;
                        }))));
    }

    private static int status(CommandContext<CommandSourceStack> context) {
        Minecraft.getInstance().execute(() -> GpuStats.lines().forEach(GpuCommands::reply));
        return 1;
    }

    private static int setCompute(CommandContext<CommandSourceStack> context, GpuConfig.Compute value) {
        GpuConfig.setCompute(value);
        reply("Compute: " + value + (SmeGpuCaps.computeSupported() ? "" : " (на этом GPU недоступен — " + SmeGpuCaps.computeUnavailableReason() + ")"));
        return 1;
    }

    private static int setVfx(CommandContext<CommandSourceStack> context, GpuConfig.Vfx value) {
        GpuConfig.setVfx(value);
        reply("VFX: " + value + " — эмиттеры переключатся при следующем запуске эффекта");
        return 1;
    }

    private static int setSkinning(CommandContext<CommandSourceStack> context, GpuConfig.Skinning value) {
        GpuConfig.setSkinning(value);
        reply("Скиннинг: " + value);
        return 1;
    }

    private static void reply(String message) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.displayClientMessage(Component.literal(message), false);
    }

    @Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {

        private Registration() {
        }

        @SubscribeEvent
        public static void onRegisterReloadListeners(net.minecraftforge.client.event.RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> {
                if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread() && SmeGpuCaps.computeSupported()) ComputeProgram.invalidateAll();
            });
        }
    }
}

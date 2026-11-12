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
            com.dimalab.storymodengine.client.vfx.gpu.GpuVfx.INSTANCE.frame();
            com.dimalab.storymodengine.client.vfx.screen.VfxScreenEffects.INSTANCE.install();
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
        VfxPreview.INSTANCE.closeAll();
        VfxEngine.INSTANCE.clear();
        VfxWind.INSTANCE.reset();
        com.dimalab.storymodengine.client.vfx.preview.VfxPostFxPreview.INSTANCE.release();
        com.dimalab.storymodengine.client.postfx.PostFxPass.INSTANCE.release();
        com.dimalab.storymodengine.client.postfx.PostFxPlayer.INSTANCE.clear();
        ModelPoses.clear();
    }

    private static int focusMode(CommandContext<CommandSourceStack> context, com.dimalab.storymodengine.client.postfx.FocusDebug mode) {
        com.dimalab.storymodengine.client.postfx.PostFxStack.INSTANCE.setFocusMode(mode);
        com.dimalab.storymodengine.client.postfx.PostFxStack.INSTANCE.rearmFocusProbe();
        reply(context, "Фокус, режим отладки: " + switch (mode) {
            case NORMAL -> "обычный";
            case NO_CAPTURE -> "без копии глубины";
            case NO_DRAW -> "копия глубины есть, проход размытия пропущен";
        });
        return 1;
    }

    private static int playPreset(CommandContext<CommandSourceStack> context, float seconds) {
        String name = StringArgumentType.getString(context, "preset");
        com.dimalab.storymodengine.client.postfx.PostFxCapabilities.INSTANCE.setEnabled(true);
        int handle = com.dimalab.storymodengine.client.postfx.PostFxPlayer.INSTANCE.play(name, seconds, 1f);
        if (handle == 0) {
            reply(context, "Пресет «" + name + "» не найден, список — /sme postfx presets");
            return 0;
        }
        reply(context, "Играет " + name + (seconds >= 0f ? ", " + seconds + " с" : ""));
        return 1;
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("sme")
                .then(Commands.literal("postfx")
                        .executes(context -> {
                            for (String line : com.dimalab.storymodengine.client.postfx.PostFxStack.INSTANCE.status()) {
                                reply(context, line);
                            }
                            return 1;
                        })
                        .then(Commands.literal("off").executes(context -> {
                            com.dimalab.storymodengine.client.postfx.PostFxCapabilities.INSTANCE.setEnabled(false);
                            reply(context, "Постобработка выключена");
                            return 1;
                        }))
                        .then(Commands.literal("on").executes(context -> {
                            com.dimalab.storymodengine.client.postfx.PostFxCapabilities.INSTANCE.setEnabled(true);
                            reply(context, "Постобработка включена");
                            return 1;
                        }))
                        .then(Commands.literal("hud")
                                .then(Commands.literal("show").executes(context -> {
                                    com.dimalab.storymodengine.client.postfx.PostFxCapabilities.INSTANCE.setHideHud(false);
                                    reply(context, "Интерфейс игры показывается вместе с эффектами (пресеты с hideHud: true всё равно скрывают)");
                                    return 1;
                                }))
                                .then(Commands.literal("hide").executes(context -> {
                                    com.dimalab.storymodengine.client.postfx.PostFxCapabilities.INSTANCE.setHideHud(true);
                                    reply(context, "Интерфейс игры скрывается во время эффектов (пресеты с hideHud: false всё равно показывают)");
                                    return 1;
                                })))
                        .then(Commands.literal("focus")
                                .then(Commands.literal("normal").executes(context -> focusMode(context, com.dimalab.storymodengine.client.postfx.FocusDebug.NORMAL)))
                                .then(Commands.literal("nocapture").executes(context -> focusMode(context, com.dimalab.storymodengine.client.postfx.FocusDebug.NO_CAPTURE)))
                                .then(Commands.literal("nodraw").executes(context -> focusMode(context, com.dimalab.storymodengine.client.postfx.FocusDebug.NO_DRAW))))
                        .then(Commands.literal("presets").executes(context -> {
                            java.util.List<com.dimalab.storymodengine.client.postfx.PostFxPreset> all =
                                    com.dimalab.storymodengine.client.postfx.PostFxPresets.INSTANCE.all();
                            if (all.isEmpty()) {
                                reply(context, "Пресетов не найдено");
                                return 0;
                            }
                            for (com.dimalab.storymodengine.client.postfx.PostFxPreset preset : all) {
                                reply(context, preset.getId() + " — " + preset.getTitle()
                                        + ", слоёв " + preset.getLayers().size()
                                        + (preset.getEndless() ? ", без предела" : ", " + preset.getDuration() + " с"));
                            }
                            return 1;
                        }))
                        .then(Commands.literal("play")
                                .then(Commands.argument("preset", StringArgumentType.word())
                                        .executes(context -> playPreset(context, -1f))
                                        .then(Commands.argument("seconds", com.mojang.brigadier.arguments.FloatArgumentType.floatArg(0f, 600f))
                                                .executes(context -> playPreset(context,
                                                        com.mojang.brigadier.arguments.FloatArgumentType.getFloat(context, "seconds"))))))
                        .then(Commands.literal("stop")
                                .executes(context -> {
                                    com.dimalab.storymodengine.client.postfx.PostFxPlayer.INSTANCE.stopAll();
                                    reply(context, "Все пресеты остановлены");
                                    return 1;
                                })
                                .then(Commands.argument("preset", StringArgumentType.word()).executes(context -> {
                                    String name = StringArgumentType.getString(context, "preset");
                                    com.dimalab.storymodengine.client.postfx.PostFxPlayer.INSTANCE.stop(name);
                                    reply(context, "Остановлен " + name);
                                    return 1;
                                })))
                        .then(Commands.literal("probe").executes(context -> {
                            boolean on = !com.dimalab.storymodengine.client.postfx.PostFxCapabilities.INSTANCE.getPassthrough();
                            com.dimalab.storymodengine.client.postfx.PostFxCapabilities.INSTANCE.setPassthrough(on);
                            com.dimalab.storymodengine.client.postfx.PostFxCapabilities.INSTANCE.setEnabled(true);
                            reply(context, on
                                    ? "Холостой прогон включён: цепочка работает, сила 0 — кадр должен остаться как есть"
                                    : "Холостой прогон выключен");
                            return 1;
                        })))
                .then(Commands.literal("vfx")
                        .then(Commands.literal("stats").executes(VfxClientHooks::stats))
                        .then(Commands.literal("debug").executes(context -> {
                            boolean on = VfxDebug.INSTANCE.toggle();
                            reply(context, "VFX debug " + (on ? "on" : "off"));
                            return 1;
                        }))
                        .then(Commands.literal("list").executes(VfxClientHooks::list))
                        .then(Commands.literal("mrt").executes(context -> {
                            com.dimalab.storymodengine.client.vfx.render.VfxSceneDepth.INSTANCE
                                    .setRestrictBuffers(!com.dimalab.storymodengine.client.vfx.render.VfxSceneDepth.INSTANCE.getRestrictBuffers());
                            reply(context, "VFX draw-buffer restriction "
                                    + (com.dimalab.storymodengine.client.vfx.render.VfxSceneDepth.INSTANCE.getRestrictBuffers() ? "on" : "off"));
                            return 1;
                        }))
                        .then(Commands.literal("depthsrc").executes(context -> {
                            com.dimalab.storymodengine.client.vfx.render.VfxSceneDepth.INSTANCE
                                    .setPreferAttachment(!com.dimalab.storymodengine.client.vfx.render.VfxSceneDepth.INSTANCE.getPreferAttachment());
                            reply(context, "VFX depth source "
                                    + (com.dimalab.storymodengine.client.vfx.render.VfxSceneDepth.INSTANCE.getPreferAttachment() ? "attachment" : "copy"));
                            return 1;
                        }))
                        .then(Commands.literal("softdebug").executes(context -> {
                            int next = (com.dimalab.storymodengine.client.vfx.render.VfxSceneDepth.INSTANCE.getDebugMode() + 1) % 3;
                            com.dimalab.storymodengine.client.vfx.render.VfxSceneDepth.INSTANCE.setDebugMode(next);
                            String name = next == 0 ? "off" : next == 1 ? "fade" : "depth";
                            reply(context, "VFX soft debug " + name);
                            return 1;
                        }))
                        .then(Commands.literal("path")
                                .executes(context -> {
                                    reply(context, "VFX path " + com.dimalab.storymodengine.client.vfx.render.VfxShaderPath.INSTANCE.resolved());
                                    return 1;
                                })
                                .then(Commands.argument("mode", StringArgumentType.word()).executes(context -> {
                                    String raw = StringArgumentType.getString(context, "mode");
                                    com.dimalab.storymodengine.client.vfx.render.VfxPathMode parsed =
                                            com.dimalab.storymodengine.client.vfx.render.VfxShaderPath.INSTANCE.parse(raw);
                                    if (parsed == null) {
                                        reply(context, "VFX path: expected auto, particles or entities");
                                        return 0;
                                    }
                                    com.dimalab.storymodengine.client.vfx.render.VfxShaderPath.INSTANCE.setMode(parsed);
                                    reply(context, "VFX path " + com.dimalab.storymodengine.client.vfx.render.VfxShaderPath.INSTANCE.resolved());
                                    return 1;
                                })))
                        .then(Commands.literal("shadowdensity")
                                .executes(context -> {
                                    reply(context, "VFX shadow density " + com.dimalab.storymodengine.client.vfx.render.VfxShadowPass.INSTANCE.getDensity());
                                    return 1;
                                })
                                .then(Commands.argument("value", com.mojang.brigadier.arguments.FloatArgumentType.floatArg(0f, 1f)).executes(context -> {
                                    float value = com.mojang.brigadier.arguments.FloatArgumentType.getFloat(context, "value");
                                    com.dimalab.storymodengine.client.vfx.render.VfxShadowPass.INSTANCE.setDensity(value);
                                    reply(context, "VFX shadow density " + value);
                                    return 1;
                                })))
                        .then(Commands.literal("shadows").executes(context -> {
                            boolean next = !com.dimalab.storymodengine.client.vfx.render.VfxShadowPass.INSTANCE.getEnabled();
                            com.dimalab.storymodengine.client.vfx.render.VfxShadowPass.INSTANCE.setEnabled(next);
                            reply(context, "VFX shadows " + (next ? "on" : "off"));
                            return 1;
                        }))
                        .then(Commands.literal("probe").executes(context -> {
                            for (String line : com.dimalab.storymodengine.client.vfx.debug.RenderProbe.INSTANCE.report()) {
                                reply(context, line);
                            }
                            return 1;
                        }))
                        .then(Commands.literal("bloom").executes(context -> {
                            com.dimalab.storymodengine.client.vfx.render.VfxBloom.INSTANCE
                                    .setEnabled(!com.dimalab.storymodengine.client.vfx.render.VfxBloom.INSTANCE.getEnabled());
                            reply(context, "VFX bloom " + (com.dimalab.storymodengine.client.vfx.render.VfxBloom.INSTANCE.getEnabled() ? "on" : "off"));
                            return 1;
                        }))
                        .then(Commands.literal("soft").executes(context -> {
                            boolean next = !com.dimalab.storymodengine.client.vfx.render.VfxSceneDepth.INSTANCE.getAllowed();
                            com.dimalab.storymodengine.client.vfx.render.VfxSceneDepth.INSTANCE.setAllowed(next);
                            com.dimalab.storymodengine.client.vfx.render.VfxSoftFallback.INSTANCE.setEnabled(next);
                            reply(context, "VFX soft particles " + (next ? "on" : "off"));
                            return 1;
                        }))
                        .then(Commands.literal("alphatest").executes(context -> {
                            boolean next = !com.dimalab.storymodengine.client.vfx.render.VfxIrisAlphaTest.INSTANCE.getEnabled();
                            com.dimalab.storymodengine.client.vfx.render.VfxIrisAlphaTest.INSTANCE.setEnabled(next);
                            reply(context, "VFX shader pack alpha test " + (next ? "relaxed" : "pack default"));
                            return 1;
                        }))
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
        for (String line : VfxStats.INSTANCE.backendLines()) {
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

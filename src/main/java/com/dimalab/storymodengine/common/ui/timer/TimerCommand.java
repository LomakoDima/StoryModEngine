package com.dimalab.storymodengine.common.ui.timer;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class TimerCommand {

    private TimerCommand() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(com.dimalab.storymodengine.common.core.SmeCommandRoot.literal()
                .then(Commands.literal("ui")
                        .then(Commands.literal("timer")
                                .then(Commands.literal("countdown")
                                        .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 86400))
                                                .executes(ctx -> {
                                                    TimerHudSystem.startCountdown(ctx.getSource().getPlayerOrException(), "debug_countdown",
                                                            IntegerArgumentType.getInteger(ctx, "seconds"), "Отсчёт");
                                                    return 1;
                                                })))
                                .then(Commands.literal("stopwatch")
                                        .executes(ctx -> {
                                            TimerHudSystem.startStopwatch(ctx.getSource().getPlayerOrException(), "debug_stopwatch", "Секундомер");
                                            return 1;
                                        }))
                                .then(Commands.literal("clear")
                                        .executes(ctx -> {
                                            TimerHudSystem.clear(ctx.getSource().getPlayerOrException());
                                            return 1;
                                        })))));
    }
}

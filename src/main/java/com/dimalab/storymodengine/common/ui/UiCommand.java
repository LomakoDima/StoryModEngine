package com.dimalab.storymodengine.common.ui;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class UiCommand {

    private UiCommand() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(com.dimalab.storymodengine.common.core.SmeCommandRoot.literal()
                .then(Commands.literal("ui")
                        .then(Commands.literal("open")
                                .then(Commands.argument("screenId", StringArgumentType.word())
                                        .executes(ctx -> open(ctx, StringArgumentType.getString(ctx, "screenId")))))
                        .then(Commands.literal("hud")
                                .then(Commands.literal("show")
                                        .then(Commands.argument("hudId", StringArgumentType.word())
                                                .executes(ctx -> showHud(ctx, StringArgumentType.getString(ctx, "hudId")))))
                                .then(Commands.literal("hide")
                                        .then(Commands.argument("hudId", StringArgumentType.word())
                                                .executes(ctx -> hideHud(ctx, StringArgumentType.getString(ctx, "hudId"))))))));
    }

    private static int open(CommandContext<CommandSourceStack> context, String screenId) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        UiSessionManager.open(player, screenId);
        return 1;
    }

    private static int showHud(CommandContext<CommandSourceStack> context, String hudId) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        UiSessionManager.openHud(player, hudId);
        return 1;
    }

    private static int hideHud(CommandContext<CommandSourceStack> context, String hudId) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        UiSessionManager.hideHud(player, hudId);
        return 1;
    }
}

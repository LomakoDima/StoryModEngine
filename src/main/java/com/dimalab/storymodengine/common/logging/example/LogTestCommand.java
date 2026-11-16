package com.dimalab.storymodengine.common.logging.example;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.logging.ChatTemplate;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.logging.EngineLogger;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class LogTestCommand {

    private LogTestCommand() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        if (!com.dimalab.storymodengine.common.core.SmeDevCommands.enabled()) {
            return;
        }
        event.getDispatcher().register(com.dimalab.storymodengine.common.core.SmeCommandRoot.literal()
                .then(Commands.literal("logtest")
                        .executes(LogTestCommand::run)));
    }

    private static int run(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();

        EngineLog.trace("Trace: verbose internals");
        EngineLog.debug("Debug: development detail, count={}", 42);
        EngineLog.info("Info: {} command executed", "logtest");
        EngineLog.success("Success: demo step completed");
        EngineLog.warn("Warning: this is only a demo, nothing is actually wrong");
        EngineLog.error("Error: simulated failure for demonstration purposes");

        EngineLog.success("Broadcast: hello to everyone currently online!").toChat();

        EngineLog.info("Broadcast: this one is styled").color(ChatFormatting.LIGHT_PURPLE).toChat();

        try {
            ServerPlayer player = source.getPlayerOrException();
            EngineLog.warn("Private: only you can see this warning").toChat(player);
        } catch (CommandSyntaxException e) {
            EngineLog.info("No player ran this command (e.g. dedicated server console) — skipped the single-player chat line");
        }

        EngineLogger network = EngineLogger.of("StoryModEngine/Network");
        network.info("Custom channel example: {} bytes sent", 128);

        EngineLog.info(Component.literal("Component example: ")
                        .append(Component.literal("bold red text").withStyle(ChatFormatting.RED, ChatFormatting.BOLD)))
                .toChat();

        EngineLogger story = EngineLog.channel("Story");
        story.setChatTemplate(ChatTemplate.DEFAULT
                .withBrackets("<", ">")
                .withSeparator(" » ")
                .withBracketStyle(Style.EMPTY.withColor(0x55FFFF).withBold(true))
                .withNameStyle(Style.EMPTY.withColor(0xFFAA00).withItalic(true))
                .withSeparatorStyle(Style.EMPTY.withColor(ChatFormatting.DARK_GRAY))
                .withMessageStyle(Style.EMPTY.withColor(0xFFFFFF)));
        story.success("Chapter loaded — fully custom RGB template").toChat();

        source.sendSuccess(() -> Component.literal("[StoryModEngine] Logging demo executed — check console and chat."), false);
        return 1;
    }
}

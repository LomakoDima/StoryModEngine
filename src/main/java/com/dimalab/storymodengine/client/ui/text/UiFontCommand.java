package com.dimalab.storymodengine.client.ui.text;

import com.dimalab.storymodengine.client.ui.text.font.UiFonts;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.nio.file.Path;
import java.util.List;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT)
public final class UiFontCommand {

    private UiFontCommand() {
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        if (!com.dimalab.storymodengine.common.core.SmeDevCommands.enabled()) {
            return;
        }
        event.getDispatcher().register(Commands.literal("sme")
                .then(Commands.literal("ui")
                        .then(Commands.literal("font")
                                .then(Commands.literal("dump")
                                        .then(Commands.argument("font", StringArgumentType.greedyString())
                                                .executes(context -> dump(StringArgumentType.getString(context, "font").trim())))))));
    }

    private static int dump(String font) {
        Minecraft minecraft = Minecraft.getInstance();
        Path directory = minecraft.gameDirectory.toPath().resolve("sme_debug").resolve("fonts");
        try {
            List<Path> files = UiFonts.dump(font, directory);
            if (files.isEmpty()) {
                reply("Font '" + font + "' is not loaded or has baked nothing yet (it falls back to vanilla when it cannot be read — see the log).");
                return 0;
            }
            reply("Wrote " + files.size() + " atlas page(s) for '" + font + "' to " + directory);
            return files.size();
        } catch (Exception e) {
            reply("Could not write the atlas: " + e);
            return 0;
        }
    }

    private static void reply(String message) {
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.sendSystemMessage(Component.literal(message));
        }
    }
}

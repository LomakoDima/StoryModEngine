package com.dimalab.storymodengine.client.editor;

import com.dimalab.storymodengine.client.editor.ui.SmeEditorScreen;
import com.dimalab.storymodengine.common.StoryModEngine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT)
public final class EditorEntry {

    private static boolean openRequested;

    private EditorEntry() {
    }

    public static void open() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        minecraft.setScreen(new SmeEditorScreen());
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        while (EditorKeyMappings.OPEN.consumeClick()) {
            if (minecraft.screen == null) {
                openRequested = true;
            }
        }
        if (openRequested && minecraft.screen == null) {
            openRequested = false;
            open();
        }
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof PauseScreen) {
            event.addListener(Button.builder(Component.literal("SME Editor"), button -> open())
                    .bounds(6, 6, 90, 20)
                    .build());
        }
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("sme")
                .then(Commands.literal("editor").executes(context -> {
                    openRequested = true;
                    return 1;
                })));
    }
}

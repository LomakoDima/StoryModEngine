package com.dimalab.storymodengine.client.editor;

import com.dimalab.storymodengine.client.editor.ui.SmeEditorScreen;
import com.dimalab.storymodengine.common.StoryModEngine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import com.dimalab.storymodengine.client.uidesigner.designer.UiDesigner;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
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

    private static final String UI_DESIGNER_LABEL = "SME UI Designer";
    private static boolean openRequested;
    private static java.lang.ref.WeakReference<Button> uiDesignerButton = new java.lang.ref.WeakReference<>(null);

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
        if (event.getScreen() instanceof TitleScreen title) {
            Button designer = Button.builder(Component.literal(UI_DESIGNER_LABEL), button -> UiDesigner.open(title, false))
                    .bounds(6, 6, 110, 20)
                    .build();
            uiDesignerButton = new java.lang.ref.WeakReference<>(designer);
            event.addListener(designer);
        }
    }

    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof TitleScreen)) {
            return;
        }
        Button button = uiDesignerButton.get();
        if (button == null || !button.visible || !event.getScreen().children().contains(button)) {
            return;
        }
        com.dimalab.storymodengine.client.editor.TitleScreenBadge.render(
                event.getGuiGraphics(), event.getScreen().width, event.getScreen().height,
                button.getX() + button.getWidth() + 4, button.getY(), button.getHeight());
    }

    @SubscribeEvent
    public static void onScreenshot(net.minecraftforge.client.event.ScreenshotEvent event) {
        java.io.File file = event.getScreenshotFile();
        String name = file == null ? "" : file.getName();
        com.dimalab.storymodengine.client.editor.ui.EditorNotifications.INSTANCE.action(
                com.dimalab.storymodengine.client.editor.ui.NoticeKind.SUCCESS,
                "Скриншот сохранён",
                name,
                "Открыть папку",
                6000L,
                () -> {
                    java.io.File folder = file == null ? null : file.getParentFile();
                    if (folder != null) {
                        net.minecraft.Util.getPlatform().openFile(folder);
                    }
                    return kotlin.Unit.INSTANCE;
                });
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

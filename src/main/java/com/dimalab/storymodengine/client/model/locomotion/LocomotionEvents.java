package com.dimalab.storymodengine.client.model.locomotion;

import com.dimalab.storymodengine.client.playermodel.PlayerModelSettings;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.movement.LocomotionRequestPacket;
import com.dimalab.storymodengine.common.network.Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT)
public final class LocomotionEvents {

    private LocomotionEvents() {
    }

    public static void sendState() {
        if (Minecraft.getInstance().getConnection() == null) {
            return;
        }
        int gait = LocomotionClient.getWalkToggled() ? LocomotionClient.WALK : LocomotionClient.RUN;
        Network.sendToServer(new LocomotionRequestPacket(gait, PlayerModelSettings.getRotationMode()));
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (event.phase != TickEvent.Phase.START || player == null) {
            return;
        }
        while (LocomotionKeyMappings.WALK.consumeClick()) {
            if (minecraft.screen == null && PlayerModelSettings.getAdvancedLocomotion()) {
                LocomotionClient.setWalkToggled(!LocomotionClient.getWalkToggled() && !player.isSprinting());
                sendState();
            }
        }
        while (LocomotionKeyMappings.ROTATION_MODE.consumeClick()) {
            if (minecraft.screen == null) {
                int next = PlayerModelSettings.getRotationMode() == LocomotionClient.LOOKING ? LocomotionClient.VELOCITY : LocomotionClient.LOOKING;
                PlayerModelSettings.setRotationMode(next);
                player.displayClientMessage(Component.translatable(next == LocomotionClient.LOOKING
                        ? "message.storymodengine.rotation_looking" : "message.storymodengine.rotation_velocity"), true);
                sendState();
            }
        }
        if ((player.isSprinting() || !PlayerModelSettings.getAdvancedLocomotion()) && LocomotionClient.getWalkToggled()) {
            LocomotionClient.setWalkToggled(false);
            sendState();
        }
        MantleClient.tick();
    }

    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (event.getEntity() instanceof LocalPlayer player && player == Minecraft.getInstance().player) {
            MantleClient.onInput(player, event.getInput());
        }
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        if (!com.dimalab.storymodengine.common.core.SmeDevCommands.enabled()) {
            return;
        }
        event.getDispatcher().register(Commands.literal("sme")
                .then(Commands.literal("loco")
                        .then(Commands.literal("debug")
                                .executes(context -> debug(!LocomotionDebug.getEnabled()))
                                .then(Commands.literal("on").executes(context -> debug(true)))
                                .then(Commands.literal("off").executes(context -> debug(false))))));
    }

    private static int debug(boolean value) {
        LocomotionDebug.setEnabled(value);
        if (!value) {
            LocomotionDebug.clear();
        }
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.displayClientMessage(Component.literal(value ? "Отладка локомоции: включена" : "Отладка локомоции: выключена"), false);
        }
        return 1;
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES && LocomotionDebug.getEnabled()) {
            LocomotionDebug.renderWorld(event.getPoseStack(), event.getCamera().getPosition());
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        if (LocomotionDebug.getEnabled()) {
            LocomotionDebug.renderHud(event.getGuiGraphics());
        }
    }

    @SubscribeEvent
    public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        sendState();
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        LocomotionClient.clear();
        MantleClient.clear();
        BodyRotation.clear();
        LocomotionDebug.clear();
    }
}

package com.dimalab.storymodengine.client.playermodel;

import com.dimalab.storymodengine.client.model.locomotion.LocomotionClient;
import com.dimalab.storymodengine.client.model.locomotion.LocomotionEvents;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.function.Consumer;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT)
public final class PlayerModelEvents {

    private PlayerModelEvents() {
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("sme")
                .then(Commands.literal("playermodel")
                        .then(toggle("on", true, value -> PlayerModelSettings.setEnabled(value), "Модель игрока: SME"))
                        .then(toggle("off", false, value -> PlayerModelSettings.setEnabled(value), "Модель игрока: ванильная"))
                        .then(Commands.literal("firstperson")
                                .then(toggle("on", true, value -> PlayerModelSettings.setFirstPerson(value), "Тело от первого лица: включено"))
                                .then(toggle("off", false, value -> PlayerModelSettings.setFirstPerson(value), "Тело от первого лица: выключено")))
                        .then(Commands.literal("locomotion")
                                .then(toggle("on", true, value -> PlayerModelSettings.setAdvancedLocomotion(value), "Продвинутая локомоция: включена"))
                                .then(toggle("off", false, value -> PlayerModelSettings.setAdvancedLocomotion(value), "Продвинутая локомоция: выключена")))
                        .then(Commands.literal("rotation")
                                .then(toggle("looking", true, value -> setRotation(LocomotionClient.LOOKING), "Поворот: по взгляду"))
                                .then(toggle("velocity", true, value -> setRotation(LocomotionClient.VELOCITY), "Поворот: по движению")))
                        .then(Commands.literal("footik")
                                .then(toggle("on", true, value -> PlayerModelSettings.setFootIk(value), "IK ног: включён"))
                                .then(toggle("off", false, value -> PlayerModelSettings.setFootIk(value), "IK ног: выключен")))));
    }

    private static void setRotation(int mode) {
        PlayerModelSettings.setRotationMode(mode);
        LocomotionEvents.sendState();
    }

    private static LiteralArgumentBuilder<CommandSourceStack> toggle(String name, boolean value, Consumer<Boolean> setter, String message) {
        return Commands.literal(name).executes(context -> {
            setter.accept(value);
            if (Minecraft.getInstance().player != null) {
                Minecraft.getInstance().player.displayClientMessage(Component.literal(message), false);
            }
            return 1;
        });
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.START || minecraft.player == null) {
            return;
        }
        while (DodgeKeyMapping.DODGE.consumeClick()) {
            if (minecraft.screen == null) {
                Dodge.tryStart(minecraft.player);
            }
        }
        Dodge.tick(minecraft.player);
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        event.setPitch(Dodge.cameraPitch(event.getPitch()));
        event.setRoll(Dodge.cameraRoll(event.getRoll()));
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && Dodge.isRolling(minecraft.player)) {
            event.setCanceled(true);
            return;
        }
        if (FirstPersonBody.active()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onClone(ClientPlayerNetworkEvent.Clone event) {
        if (event.getOldPlayer() != null && event.getOldPlayer().isDeadOrDying()) {
            VanillaPoseState.noteRespawn();
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        VanillaPoseState.INSTANCE.clear();
        Dodge.INSTANCE.clear();
    }
}

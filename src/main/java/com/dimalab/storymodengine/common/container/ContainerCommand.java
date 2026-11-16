package com.dimalab.storymodengine.common.container;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class ContainerCommand {

    private static final double NEAREST_RANGE = 16.0D;

    private ContainerCommand() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(com.dimalab.storymodengine.common.core.SmeCommandRoot.literal()
                .then(Commands.literal("container")
                        .then(Commands.literal("demo").requires(source -> com.dimalab.storymodengine.common.core.SmeDevCommands.enabled())
                                .executes(ctx -> {
                                    SmeContainers.openDemo(ctx.getSource().getPlayerOrException());
                                    return 1;
                                }))
                        .then(Commands.literal("open")
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .executes(ctx -> {
                                            SmeContainers.openScript(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "name"));
                                            return 1;
                                        })))
                        .then(Commands.literal("npc")
                                .executes(ctx -> withNearest(ctx, (player, npc) -> SmeContainers.openNpcInventory(player, npc))))
                        .then(Commands.literal("trade")
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .executes(ctx -> withNearest(ctx, (player, npc) ->
                                                SmeContainers.openTrade(player, npc, StringArgumentType.getString(ctx, "name"))))))));
    }

    private static int withNearest(CommandContext<CommandSourceStack> context, java.util.function.BiConsumer<ServerPlayer, NpcEntity> action) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        NpcEntity npc = player.serverLevel()
                .getEntitiesOfClass(NpcEntity.class, player.getBoundingBox().inflate(NEAREST_RANGE))
                .stream()
                .min(Comparator.comparingDouble(player::distanceToSqr))
                .orElse(null);
        if (npc == null) {
            context.getSource().sendFailure(Component.literal("No NPC within " + (int) NEAREST_RANGE + " blocks."));
            return 0;
        }
        action.accept(player, npc);
        return 1;
    }
}

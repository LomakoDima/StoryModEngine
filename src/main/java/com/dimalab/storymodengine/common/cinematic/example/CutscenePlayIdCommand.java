package com.dimalab.storymodengine.common.cinematic.example;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.cinematic.CinematicManager;
import com.dimalab.storymodengine.common.cinematic.CutsceneDefinition;
import com.dimalab.storymodengine.common.cinematic.anchor.CutsceneAnchor;
import com.dimalab.storymodengine.common.cinematic.registry.CutsceneRegistry;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.function.Function;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class CutscenePlayIdCommand {

    private CutscenePlayIdCommand() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(com.dimalab.storymodengine.common.core.SmeCommandRoot.literal()
                .then(Commands.literal("cutscene")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("id")
                                .then(Commands.argument("cutscene", ResourceLocationArgument.id())
                                        .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(CutsceneRegistry.ids(), builder))
                                        .executes(context -> play(context, c -> CutsceneAnchor.RECORDED))
                                        .then(Commands.literal("here")
                                                .executes(context -> play(context, c -> CutsceneAnchor.player(true, false)))
                                                .then(Commands.literal("follow")
                                                        .executes(context -> play(context, c -> CutsceneAnchor.player(true, true)))))
                                        .then(near())
                                        .then(Commands.literal("at")
                                                .then(Commands.argument("position", Vec3Argument.vec3())
                                                        .executes(context -> play(context, c -> at(c, 0f, false)))
                                                        .then(Commands.argument("yaw", FloatArgumentType.floatArg(-360f, 360f))
                                                                .executes(context -> play(context,
                                                                        c -> at(c, FloatArgumentType.getFloat(c, "yaw"), true))))))))));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> near() {
        return Commands.literal("near")
                .then(Commands.argument("entity", EntityArgument.entity())
                        .executes(context -> play(context, c -> entity(c, false)))
                        .then(Commands.literal("follow")
                                .executes(context -> play(context, c -> entity(c, true)))));
    }

    private static CutsceneAnchor entity(CommandContext<CommandSourceStack> context, boolean follow) {
        try {
            Entity entity = EntityArgument.getEntity(context, "entity");
            return CutsceneAnchor.entity(entity.getId(), true, follow);
        } catch (CommandSyntaxException e) {
            return CutsceneAnchor.RECORDED;
        }
    }

    private static CutsceneAnchor at(CommandContext<CommandSourceStack> context, float yaw, boolean hasYaw) {
        Vec3 position = Vec3Argument.getVec3(context, "position");
        return CutsceneAnchor.position((float) position.x, (float) position.y, (float) position.z, yaw, hasYaw);
    }

    private static int play(CommandContext<CommandSourceStack> context,
                            Function<CommandContext<CommandSourceStack>, CutsceneAnchor> placement) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        ResourceLocation id = ResourceLocationArgument.getId(context, "cutscene");
        CutsceneDefinition definition = CutsceneRegistry.get(id);
        if (definition == null) {
            EngineLog.channel("Cinematic").error("No cutscene '{}' is registered", id).toChat(player);
            return 0;
        }
        CinematicManager.play(player, definition, Map.of(), placement.apply(context));
        return 1;
    }
}

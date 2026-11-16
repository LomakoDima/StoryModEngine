package com.dimalab.storymodengine.common.vfx;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class VfxCommand {

    private VfxCommand() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(com.dimalab.storymodengine.common.core.SmeCommandRoot.literal()
                .then(Commands.literal("vfx")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("play")
                                .then(Commands.argument("effect", ResourceLocationArgument.id())
                                        .executes(context -> play(context, context.getSource().getPosition(), ""))
                                        .then(Commands.argument("pos", Vec3Argument.vec3())
                                                .executes(context -> play(context, Vec3Argument.getVec3(context, "pos"), ""))
                                                .then(Commands.argument("params", StringArgumentType.greedyString())
                                                        .executes(context -> play(context, Vec3Argument.getVec3(context, "pos"), StringArgumentType.getString(context, "params")))))))
                        .then(Commands.literal("on")
                                .then(Commands.argument("target", EntityArgument.entity())
                                        .then(Commands.argument("effect", ResourceLocationArgument.id())
                                                .executes(context -> playOn(context, ""))
                                                .then(Commands.argument("params", StringArgumentType.greedyString())
                                                        .executes(context -> playOn(context, StringArgumentType.getString(context, "params")))))))
                        .then(Commands.literal("bone")
                                .then(Commands.argument("target", EntityArgument.entity())
                                        .then(Commands.argument("effect", ResourceLocationArgument.id())
                                                .then(Commands.argument("bone", StringArgumentType.string())
                                                        .executes(context -> playOnBone(context, ""))
                                                        .then(Commands.argument("params", StringArgumentType.greedyString())
                                                                .executes(context -> playOnBone(context, StringArgumentType.getString(context, "params"))))))))
                        .then(Commands.literal("beam")
                                .then(Commands.argument("from", EntityArgument.entity())
                                        .then(Commands.argument("to", EntityArgument.entity())
                                                .then(Commands.argument("effect", ResourceLocationArgument.id())
                                                        .executes(context -> beam(context, ""))
                                                        .then(Commands.argument("params", StringArgumentType.greedyString())
                                                                .executes(context -> beam(context, StringArgumentType.getString(context, "params"))))))))
                        .then(Commands.literal("wind")
                                .then(Commands.argument("angle", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(-360, 360))
                                        .then(Commands.argument("strength", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(0, 30))
                                                .executes(context -> wind(context)))))
                        .then(Commands.literal("stop")
                                .executes(context -> {
                                    ServerVfx.stopAll(context.getSource().getLevel());
                                    context.getSource().sendSuccess(() -> Component.literal("Stopping all VFX"), false);
                                    return 1;
                                }))));
    }

    private static Map<String, Double> params(CommandContext<CommandSourceStack> context, String text) {
        try {
            return VfxParams.parse(text);
        } catch (IllegalArgumentException e) {
            context.getSource().sendFailure(Component.literal(e.getMessage()));
            return null;
        }
    }

    private static int play(CommandContext<CommandSourceStack> context, Vec3 position, String text) {
        Map<String, Double> params = params(context, text);
        if (params == null) {
            return 0;
        }
        ResourceLocation effect = ResourceLocationArgument.getId(context, "effect");
        ServerEffectHandle handle = ServerVfx.play(context.getSource().getLevel(), effect, position, params);
        context.getSource().sendSuccess(() -> Component.literal("VFX " + effect + " → " + handle.recipientCount() + " player(s)"), false);
        return 1;
    }

    private static int playOnBone(CommandContext<CommandSourceStack> context, String text) throws CommandSyntaxException {
        Map<String, Double> params = params(context, text);
        if (params == null) {
            return 0;
        }
        Entity target = EntityArgument.getEntity(context, "target");
        ResourceLocation effect = ResourceLocationArgument.getId(context, "effect");
        String bone = StringArgumentType.getString(context, "bone");
        ServerVfx.playOn(target, effect, Vec3.ZERO, true, params, bone);
        context.getSource().sendSuccess(() -> Component.literal("VFX " + effect + " on bone '" + bone + "' of " + target.getDisplayName().getString()), false);
        return 1;
    }

    private static int beam(CommandContext<CommandSourceStack> context, String text) throws CommandSyntaxException {
        Map<String, Double> params = params(context, text);
        if (params == null) {
            return 0;
        }
        Entity from = EntityArgument.getEntity(context, "from");
        Entity to = EntityArgument.getEntity(context, "to");
        ResourceLocation effect = ResourceLocationArgument.getId(context, "effect");
        ServerVfx.playBeam(from, "", to, "", effect, params);
        context.getSource().sendSuccess(() -> Component.literal("VFX beam " + effect + ": " + from.getDisplayName().getString() + " → " + to.getDisplayName().getString()), false);
        return 1;
    }

    private static int wind(CommandContext<CommandSourceStack> context) {
        double angle = com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(context, "angle");
        double strength = com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(context, "strength");
        VfxWindSystem.set(context.getSource().getServer(), (float) angle, (float) strength,
                com.dimalab.storymodengine.common.world.WorldSettingsData.get(context.getSource().getServer()).windGust());
        context.getSource().sendSuccess(() -> Component.literal("VFX wind " + angle + "° × " + strength), false);
        return 1;
    }

    private static int playOn(CommandContext<CommandSourceStack> context, String text) throws CommandSyntaxException {
        Map<String, Double> params = params(context, text);
        if (params == null) {
            return 0;
        }
        Entity target = EntityArgument.getEntity(context, "target");
        ResourceLocation effect = ResourceLocationArgument.getId(context, "effect");
        ServerVfx.playOn(target, effect, Vec3.ZERO, true, params);
        context.getSource().sendSuccess(() -> Component.literal("VFX " + effect + " attached to " + target.getDisplayName().getString()), false);
        return 1;
    }
}

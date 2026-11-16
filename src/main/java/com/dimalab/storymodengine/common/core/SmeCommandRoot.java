package com.dimalab.storymodengine.common.core;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

public final class SmeCommandRoot {

    public static final int PERMISSION_LEVEL = 2;

    private SmeCommandRoot() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> literal() {
        return Commands.literal("sme").requires(source -> source.hasPermission(PERMISSION_LEVEL));
    }
}

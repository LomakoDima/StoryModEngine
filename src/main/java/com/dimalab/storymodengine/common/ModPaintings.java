package com.dimalab.storymodengine.common;

import com.dimalab.storymodengine.api.content.AutoContent;
import com.dimalab.storymodengine.common.content.ContentHolder;
import net.minecraft.world.entity.decoration.PaintingVariant;

import java.util.function.Supplier;

public class ModPaintings {

    @AutoContent
    public static final Supplier<PaintingVariant> STARRY_NIGHT = ContentHolder.of(() -> new PaintingVariant(16, 16));
}

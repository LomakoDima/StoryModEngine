package com.dimalab.storymodengine.common;

import com.dimalab.storymodengine.api.content.AutoContent;
import com.dimalab.storymodengine.common.content.ContentHolder;
import net.minecraft.core.particles.SimpleParticleType;

import java.util.function.Supplier;

public class ModParticles {

    @AutoContent
    public static final Supplier<SimpleParticleType> SPARKLE = ContentHolder.of(() -> new SimpleParticleType(false));
}

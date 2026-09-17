package com.dimalab.storymodengine.common.cinematic.example;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.cinematic.CutsceneDefinition;
import com.dimalab.storymodengine.api.cinematic.annotation.AutoCutscene;
import net.minecraft.resources.ResourceLocation;

import static com.dimalab.storymodengine.common.cinematic.CutsceneDefinition.pos;
import static com.dimalab.storymodengine.common.cinematic.CutsceneDefinition.rot;

public final class CutsceneExamples {

    @AutoCutscene
    public static final CutsceneDefinition SIMPLE_EXAMPLE = CutsceneDefinition.define(id("simple_example"))
            .duration(60)
            .shot(0, 60, camera -> camera
                    .position(0, pos(0, 70, 0))
                    .position(60, pos(0, 70, 10))
                    .rotation(0, rot(0, 0)))
            .subtitle("Hello, world.", 10, 30)
            .build();

    private CutsceneExamples() {
    }

    static ResourceLocation id(String path) {
        return new ResourceLocation(StoryModEngine.MODID, path);
    }
}

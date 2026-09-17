package com.dimalab.storymodengine.common.scripting.example;

import com.dimalab.storymodengine.common.scripting.registry.ZoneRegistry;
import net.minecraft.core.BlockPos;

public final class DemoZones {

    private DemoZones() {
    }

    public static void register() {
        ZoneRegistry.register("village_gate", new BlockPos(0, 64, 0), 10);
    }
}

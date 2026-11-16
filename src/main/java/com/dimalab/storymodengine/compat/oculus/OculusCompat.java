package com.dimalab.storymodengine.compat.oculus;

import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.loading.LoadingModList;

public final class OculusCompat {

    public static final String OCULUS = "oculus";
    public static final String LEGACY_ADDON = "oculussmecompat";

    private static boolean initialized;

    private OculusCompat() {
    }

    public static boolean oculusPresent() {
        LoadingModList mods = LoadingModList.get();
        return mods != null && mods.getModFileById(OCULUS) != null;
    }

    public static boolean legacyAddonPresent() {
        LoadingModList mods = LoadingModList.get();
        return mods != null && mods.getModFileById(LEGACY_ADDON) != null;
    }

    public static boolean active() {
        return oculusPresent() && !legacyAddonPresent();
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        if (!oculusPresent()) {
            return;
        }
        if (legacyAddonPresent()) {
            EngineLog.channel("Oculus").warn("The separate OculusSMECompat mod is installed; its features are now built into StoryModEngine. Remove oculussmecompat from the mods folder.");
            return;
        }
        if (!mixinsApplied()) {
            EngineLog.channel("Oculus").warn("Oculus detected, but the StoryModEngine Oculus mixins did not apply; instanced models under shader packs use the immediate fallback");
            return;
        }
        MinecraftForge.EVENT_BUS.register(OculusInstancingIntegration.class);
        EngineLog.channel("Oculus").info("Oculus detected, mixins applied: instanced models and VFX shadows follow the active shader pack");
    }

    private static boolean mixinsApplied() {
        try {
            Class<?> pipeline = Class.forName("net.irisshaders.iris.pipeline.IrisRenderingPipeline", false, OculusCompat.class.getClassLoader());
            return IrisRenderingPipelineExtension.class.isAssignableFrom(pipeline);
        } catch (Throwable e) {
            EngineLog.channel("Oculus").warn("Could not inspect the Oculus pipeline class: {}", e.toString());
            return false;
        }
    }
}

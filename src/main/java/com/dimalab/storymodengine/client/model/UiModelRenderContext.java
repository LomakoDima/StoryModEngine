package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.api.entity.NpcAnimationMode;
import org.jetbrains.annotations.Nullable;

public final class UiModelRenderContext {

    private static boolean active;
    private static Object instanceKey;
    @Nullable
    private static String clipOverride;
    private static NpcAnimationMode clipMode = NpcAnimationMode.LOOP;

    private UiModelRenderContext() {
    }

    public static void run(Object key, @Nullable String clip, @Nullable NpcAnimationMode mode, Runnable draw) {
        boolean previousActive = active;
        Object previousKey = instanceKey;
        String previousClip = clipOverride;
        NpcAnimationMode previousMode = clipMode;
        active = true;
        instanceKey = key;
        clipOverride = clip == null || clip.isEmpty() ? null : clip;
        clipMode = mode == null ? NpcAnimationMode.LOOP : mode;
        try {
            draw.run();
        } finally {
            active = previousActive;
            instanceKey = previousKey;
            clipOverride = previousClip;
            clipMode = previousMode;
        }
    }

    public static boolean isActive() {
        return active;
    }

    public static Object instanceKey() {
        return instanceKey;
    }

    @Nullable
    public static String clipOverride() {
        return clipOverride;
    }

    public static NpcAnimationMode clipMode() {
        return clipMode;
    }
}

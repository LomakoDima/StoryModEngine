package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.api.entity.NpcAnimationMode;
import org.jetbrains.annotations.Nullable;

/**
 * Marks the stretch of rendering in which the UI draws one entity as a portrait (see {@code SmeUiRenderer.drawEntity}), so
 * the model pipeline can treat it as one:
 * <ul>
 *   <li>{@link GltfModelLayer} poses the model on an instance belonging to the portrait ({@link #instanceKey()}), so a
 *       portrait has its own pose and animation clock even while the same entity is drawn in the world this very frame
 *       — {@link ModelInstance}'s once-per-frame guard would otherwise hand it the world's pose — and never throttles it
 *       by camera distance;</li>
 *   <li>{@code NpcRenderer} plays {@link #clipOverride()} instead of the clip the NPC itself was told to play, and draws
 *       no name tag.</li>
 * </ul>
 *
 * <p>Rendering is single-threaded, so plain static state is enough; {@link #run} always puts back what it replaced.
 */
public final class UiModelRenderContext {

    private static boolean active;
    private static Object instanceKey;
    @Nullable
    private static String clipOverride;
    private static NpcAnimationMode clipMode = NpcAnimationMode.LOOP;

    private UiModelRenderContext() {
    }

    /**
     * Runs {@code draw} as a portrait identified by {@code key} (the UI widget drawing it), optionally playing {@code clip}
     * the way {@code mode} says.
     */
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

    /** The portrait being drawn — what its own model instance is keyed by. Only meaningful while {@link #isActive()}. */
    public static Object instanceKey() {
        return instanceKey;
    }

    /** A clip this portrait plays instead of the NPC's own, or {@code null} to mirror the NPC. */
    @Nullable
    public static String clipOverride() {
        return clipOverride;
    }

    public static NpcAnimationMode clipMode() {
        return clipMode;
    }
}

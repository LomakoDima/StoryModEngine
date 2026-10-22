package com.dimalab.storymodengine.common.model;

import com.dimalab.storymodengine.common.model.rig.HumanoidRoles;
import com.dimalab.storymodengine.common.model.rig.RigBone;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;

public record ModelMetadata(List<RigBone> rig, Facing facing, Map<String, String> aliases,
                             Integer skinMaterialIndex, String animationController,
                             boolean disableInstanceCulling, List<String> hitboxExcludeNodes,
                             RenderPath forceRenderPath, Map<String, List<AnimationEventDef>> events,
                             List<ResourceLocation> animationLibraries, HumanoidRoles humanoid) {

    public static final ModelMetadata EMPTY = new ModelMetadata(List.of(), Facing.AUTO, Map.of(), null, null, false, List.of(), null, Map.of(), List.of());

    public ModelMetadata(List<RigBone> rig, Facing facing, Map<String, String> aliases,
                         Integer skinMaterialIndex, String animationController,
                         boolean disableInstanceCulling, List<String> hitboxExcludeNodes,
                         RenderPath forceRenderPath, Map<String, List<AnimationEventDef>> events,
                         List<ResourceLocation> animationLibraries) {
        this(rig, facing, aliases, skinMaterialIndex, animationController, disableInstanceCulling, hitboxExcludeNodes,
                forceRenderPath, events, animationLibraries, null);
    }

    public boolean hasHumanoid() {
        return humanoid != null;
    }

    public static final String EXTENSION = ".smemeta";

    public enum Facing {
        AUTO,
        GLTF,
        MINECRAFT
    }

    public boolean hasRig() {
        return !rig.isEmpty();
    }

    public boolean hasAliases() {
        return !aliases.isEmpty();
    }

    public boolean hasSkinMaterialOverride() {
        return skinMaterialIndex != null;
    }

    public boolean hasAnimationController() {
        return animationController != null && !animationController.isEmpty();
    }

    public boolean hasHitboxExcludeNodes() {
        return !hitboxExcludeNodes.isEmpty();
    }

    public boolean hasEvents() {
        return !events.isEmpty();
    }

    public boolean hasAnimationLibraries() {
        return !animationLibraries.isEmpty();
    }

    public boolean hasForceRenderPath() {
        return forceRenderPath != null;
    }
}

package com.dimalab.storymodengine.common.model;

import com.dimalab.storymodengine.common.model.anim.AnimationLibraryLoader;
import com.dimalab.storymodengine.common.model.gltf.GltfModelParser;
import com.dimalab.storymodengine.common.model.rig.ModelAliases;
import com.dimalab.storymodengine.common.model.rig.ModelRig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

public final class ModelLoading {

    private ModelLoading() {
    }

    public static ResourceLocation metadataIdFor(ResourceLocation modelId) {
        return new ResourceLocation(modelId.getNamespace(), modelId.getPath() + ModelMetadata.EXTENSION);
    }

    public static ModelDefinition load(ResourceLocation id, byte[] modelBytes, byte[] metadataBytes, ResourceManager resourceManager) {
        ModelMetadata metadata = metadataBytes == null
                ? ModelMetadata.EMPTY
                : ModelMetadataLoader.parse(metadataIdFor(id), metadataBytes);

        ModelDefinition definition = GltfModelParser.parse(id, modelBytes, resourceManager, metadata);
        if (metadata.hasAliases()) {
            definition = ModelAliases.apply(definition, metadata.aliases());
        }
        if (metadata.hasRig()) {
            definition = ModelRig.apply(definition, metadata.rig());
        }
        return metadata.hasAnimationLibraries()
                ? AnimationLibraryLoader.merge(definition, metadata.animationLibraries(), resourceManager)
                : definition;
    }
}

package com.dimalab.storymodengine.api.content;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.function.Consumer;

public class AutoFluidType extends FluidType {

    public AutoFluidType(Properties properties) {
        super(properties);
    }

    @Override
    public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) {
        ResourceLocation key = ForgeRegistries.FLUID_TYPES.get().getKey(this);
        String stillPath = key.getPath() + "_still";
        String flowPath = key.getPath() + "_flow";
        ResourceLocation still = ResourceLocation.fromNamespaceAndPath(key.getNamespace(), "block/" + stillPath);
        ResourceLocation flowing = ResourceLocation.fromNamespaceAndPath(key.getNamespace(), "block/" + flowPath);

        consumer.accept(new IClientFluidTypeExtensions() {
            @Override
            public ResourceLocation getStillTexture() {
                return still;
            }

            @Override
            public ResourceLocation getFlowingTexture() {
                return flowing;
            }
        });
    }
}

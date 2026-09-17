package com.dimalab.storymodengine.common.content;

import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraftforge.registries.RegistryObject;

import java.util.function.Supplier;

final class FluidContentExpander implements ContentExpander<FluidType> {

    @Override
    public void expand(ExpansionContext<FluidType> ctx) {
        String id = ctx.id();

        RegistryObject<ForgeFlowingFluid.Source>[] stillRef = newRef();
        RegistryObject<ForgeFlowingFluid.Flowing>[] flowingRef = newRef();
        RegistryObject<LiquidBlock>[] blockRef = newRef();
        RegistryObject<BucketItem>[] bucketRef = newRef();

        ForgeFlowingFluid.Properties properties = new ForgeFlowingFluid.Properties(
                ctx.primary(),
                () -> stillRef[0].get(),
                () -> flowingRef[0].get())
                .block(() -> blockRef[0].get())
                .bucket(() -> bucketRef[0].get());

        stillRef[0] = ctx.register(ForgeFlowingFluid.Source.class, id,
                () -> new ForgeFlowingFluid.Source(properties));
        flowingRef[0] = ctx.register(ForgeFlowingFluid.Flowing.class, "flowing_" + id,
                () -> new ForgeFlowingFluid.Flowing(properties));

        Supplier<ForgeFlowingFluid.Source> stillSupplier = () -> stillRef[0].get();
        blockRef[0] = ctx.register(LiquidBlock.class, id,
                () -> new LiquidBlock(stillSupplier, BlockBehaviour.Properties.copy(Blocks.WATER)));
        bucketRef[0] = ctx.register(BucketItem.class, id + "_bucket",
                () -> new BucketItem(stillSupplier, new Item.Properties().stacksTo(1)));
    }

    @SuppressWarnings("unchecked")
    private static <T> RegistryObject<T>[] newRef() {
        return new RegistryObject[1];
    }
}

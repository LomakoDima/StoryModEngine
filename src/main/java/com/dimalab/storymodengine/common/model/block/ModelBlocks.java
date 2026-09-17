package com.dimalab.storymodengine.common.model.block;

import com.dimalab.storymodengine.api.content.AutoContent;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.content.ContentHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.function.Supplier;

public final class ModelBlocks {

    @AutoContent
    public static final Supplier<Block> MODEL_BLOCK = ContentHolder.of(ModelBlock::new);

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, StoryModEngine.MODID);

    public static final RegistryObject<BlockEntityType<ModelBlockEntity>> MODEL_BLOCK_ENTITY =
            BLOCK_ENTITIES.register("model_block", () ->
                    BlockEntityType.Builder.of(ModelBlockEntity::new, MODEL_BLOCK.get()).build(null));

    private ModelBlocks() {
    }

    public static void register(IEventBus modEventBus) {
        BLOCK_ENTITIES.register(modEventBus);
    }
}

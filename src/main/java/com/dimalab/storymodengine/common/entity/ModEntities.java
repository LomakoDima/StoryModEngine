package com.dimalab.storymodengine.common.entity;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.entity.custom.ModelEntity;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, StoryModEngine.MODID);

    public static final RegistryObject<EntityType<NpcEntity>> NPC =
            ENTITY_TYPES.register("npc", () -> EntityType.Builder.of(NpcEntity::new, MobCategory.CREATURE)
                    .sized(NpcEntity.DEFAULT_BODY_WIDTH, 1.95f)
                    .clientTrackingRange(10)
                    .build("npc"));

    public static final RegistryObject<EntityType<ModelEntity>> MODEL =
            ENTITY_TYPES.register("model", () -> EntityType.Builder.<ModelEntity>of(ModelEntity::new, MobCategory.MISC)
                    .sized(1.0f, 1.0f)
                    .clientTrackingRange(16)
                    .build("model"));

    public static final RegistryObject<EntityType<com.dimalab.storymodengine.common.actor.SmeActorEntity>> ACTOR =
            ENTITY_TYPES.register("actor", () -> EntityType.Builder.<com.dimalab.storymodengine.common.actor.SmeActorEntity>of(
                            com.dimalab.storymodengine.common.actor.SmeActorEntity::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f)
                    .fireImmune()
                    .clientTrackingRange(16)
                    .updateInterval(10)
                    .build("actor"));

    private ModEntities() {
    }

    public static void register(IEventBus eventBus) {
        ENTITY_TYPES.register(eventBus);
    }

    @Mod.EventBusSubscriber(modid = StoryModEngine.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Attributes {

        private Attributes() {
        }

        @SubscribeEvent
        public static void registerAttributes(EntityAttributeCreationEvent event) {
            event.put(ModEntities.NPC.get(), NpcEntity.createAttributes().build());
        }
    }
}

package com.dimalab.storymodengine.common;

import com.dimalab.storymodengine.common.core.EngineBootstrap;
import com.dimalab.storymodengine.common.core.EventBusSubscriberBootstrap;
import com.dimalab.storymodengine.common.entity.ModEntities;
import com.dimalab.storymodengine.common.model.block.ModelBlocks;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.slf4j.Logger;
import thedarkcolour.kotlinforforge.KotlinModLoadingContext;

// The value here should match an entry in the META-INF/mods.toml file
@Mod(StoryModEngine.MODID)
public class StoryModEngine {

    // Define mod id in a common place for everything to reference
    public static final String MODID = "storymodengine";
    // Directly reference a slf4j logger
    private static final Logger LOGGER = LogUtils.getLogger();
    // Create a Deferred Register to hold CreativeModeTabs which will all be registered under the "storymodengine" namespace
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    // The mod's actual content lives in ModItems (see that class) — a plain Java class with
    // @AutoContent fields, nothing more. ContentDiscovery.run(modEventBus) below finds it
    // automatically; this class doesn't need to know it exists.

    // Creates a creative tab with the id "storymodengine:example_tab" for the ruby item, that is placed after the combat tab
    public static final RegistryObject<CreativeModeTab> EXAMPLE_TAB = CREATIVE_MODE_TABS.register("example_tab", () -> CreativeModeTab.builder().withTabsBefore(CreativeModeTabs.COMBAT).icon(() -> ModItems.BISMUTH.get().getDefaultInstance()).displayItems((parameters, output) -> {
        output.accept(ModItems.BISMUTH.get());
        output.accept(ModItems.BISMUTH_BLOCK.get());// Add the ruby item to the tab. For your own tabs, this method is preferred over the event
    }).build());

    public StoryModEngine() {
        // Switching mods.toml's modLoader to "kotlinforforge" (to introduce Kotlin for the UI layer,
        // see client/ui/**) means Forge hands this constructor a KotlinModLoadingContext, not an
        // FMLJavaModLoadingContext — the two are unrelated types (confirmed via a real crash:
        // ClassCastException: KotlinModLoadingContext cannot be cast to FMLJavaModLoadingContext).
        // KotlinModLoadingContext.Companion.get().getKEventBus() is KFF's own equivalent accessor —
        // verified directly against the resolved kfflang-4.10.0.jar's real bytecode (javap), not
        // assumed from docs.
        IEventBus modEventBus = KotlinModLoadingContext.Companion.get().getKEventBus();

        // KotlinForForge's own automatic @Mod.EventBusSubscriber injection only recognizes Kotlin
        // objects/file-facades (confirmed by decompiling kfflang's AutoKotlinEventBusSubscriber —
        // it asks Kotlin reflection for a KClass's objectInstance, gets null for a plain Java class,
        // and silently skips registering it). Since switching modLoader to "kotlinforforge" means
        // KotlinModContainer (not FMLModContainer) builds this mod, every plain-Java
        // @Mod.EventBusSubscriber class in this mod — every /sme debug command among them — stopped
        // being auto-registered at all. Forge's own AutomaticEventSubscriber.inject(...) looked like
        // a drop-in fix (it's a public, ModContainer-agnostic utility) but its Bus.MOD branch
        // unconditionally calls FMLJavaModLoadingContext.get(), which itself hard-crashes
        // (ClassCastException) once the active context is a KotlinModLoadingContext — confirmed via a
        // real crash. EventBusSubscriberBootstrap is a from-scratch, Kotlin-safe reimplementation:
        // same annotation scan, but Bus.MOD subscribers register onto the modEventBus we already hold
        // here directly, never touching FMLJavaModLoadingContext at all.
        EventBusSubscriberBootstrap.inject(MODID, modEventBus, StoryModEngine.class.getClassLoader());

        // Register the commonSetup method for modloading
        modEventBus.addListener(this::commonSetup);

        // One call: discovers every @AutoContent field, registers it (with Block companions like
        // BlockItem) and arms the generated resource pack (blockstates/models) — no runData, no
        // hand-authored JSON.
        EngineBootstrap.init(modEventBus);

        // Register the Deferred Register to the mod event bus so tabs get registered
        CREATIVE_MODE_TABS.register(modEventBus);

        // Registers the NPC and prop entity types (see common.entity.ModEntities) — client-side
        // renderer registration happens separately in client.entity.ModEntityRenderers, gated to
        // Dist.CLIENT the same way every other client-only registration in this mod already is.
        ModEntities.register(modEventBus);

        // The model block itself is discovered by @AutoContent; only its BlockEntityType needs
        // explicit registration (see ModelBlocks' own Javadoc for why).
        ModelBlocks.register(modEventBus);

        // Register ourselves for server and other game events we are interested in
        MinecraftForge.EVENT_BUS.register(this);

        // Register our mod's ForgeConfigSpec so that Forge can create and load the config file for us
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        // Some common setup code
        LOGGER.info("HELLO FROM COMMON SETUP");
        LOGGER.info("DIRT BLOCK >> {}", ForgeRegistries.BLOCKS.getKey(Blocks.DIRT));

        if (Config.logDirtBlock) LOGGER.info("DIRT BLOCK >> {}", ForgeRegistries.BLOCKS.getKey(Blocks.DIRT));

        LOGGER.info(Config.magicNumberIntroduction + Config.magicNumber);

        // Pre-existing MDK-template debug code, unrelated to the UI framework work — guarded here
        // only because it NPEs in this dev environment (Config.items is populated by a config-load
        // event that apparently hasn't fired by this point) and was blocking in-game verification.
        if (Config.items != null) {
            Config.items.forEach((item) -> LOGGER.info("ITEM >> {}", item.toString()));
        }
    }

    // You can use SubscribeEvent and let the Event Bus discover methods to call
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        // Do something when the server starts
        LOGGER.info("HELLO from server starting");
    }

    // You can use EventBusSubscriber to automatically register all static methods in the class annotated with @SubscribeEvent
    @Mod.EventBusSubscriber(modid = MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientModEvents {

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            // Some client setup code
            LOGGER.info("HELLO FROM CLIENT SETUP");
            LOGGER.info("MINECRAFT NAME >> {}", Minecraft.getInstance().getUser().getName());
        }
    }
}

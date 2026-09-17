package com.dimalab.storymodengine.common.core;

import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.forgespi.language.ModFileScanData;
import org.objectweb.asm.Type;

import java.util.Arrays;

public final class EventBusSubscriberBootstrap {

    private static final Type EVENT_BUS_SUBSCRIBER = Type.getType(Mod.EventBusSubscriber.class);

    private EventBusSubscriberBootstrap() {
    }

    public static void inject(String modId, IEventBus modEventBus, ClassLoader classLoader) {
        ModFileScanData scanData = ModList.get().getModFileById(modId).getFile().getScanResult();
        for (ModFileScanData.AnnotationData data : scanData.getAnnotations()) {
            if (!EVENT_BUS_SUBSCRIBER.equals(data.annotationType())) {
                continue;
            }
            String className = data.clazz().getClassName();
            try {
                Class<?> clazz = Class.forName(className, true, classLoader);
                Mod.EventBusSubscriber annotation = clazz.getAnnotation(Mod.EventBusSubscriber.class);
                if (annotation == null) {
                    continue;
                }
                String annotationModId = annotation.modid().isEmpty() ? modId : annotation.modid();
                if (!modId.equals(annotationModId) || !Arrays.asList(annotation.value()).contains(FMLEnvironment.dist)) {
                    continue;
                }
                if (annotation.bus() == Mod.EventBusSubscriber.Bus.MOD) {
                    modEventBus.register(clazz);
                } else {
                    MinecraftForge.EVENT_BUS.register(clazz);
                }
            } catch (ClassNotFoundException e) {
                EngineLog.channel("Core").warn("[{}] Failed to load @EventBusSubscriber class {}: {}", modId, className, e.toString());
            }
        }
    }
}

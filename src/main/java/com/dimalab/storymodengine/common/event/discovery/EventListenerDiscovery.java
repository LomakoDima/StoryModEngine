package com.dimalab.storymodengine.common.event.discovery;

import com.dimalab.storymodengine.common.event.EventBus;
import com.dimalab.storymodengine.api.event.SubscribeEvent;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.ModFileScanData;

import java.lang.annotation.ElementType;
import java.util.LinkedHashSet;
import java.util.Set;

public final class EventListenerDiscovery {

    private static final org.objectweb.asm.Type SUBSCRIBE_EVENT = org.objectweb.asm.Type.getType(SubscribeEvent.class);

    private EventListenerDiscovery() {
    }

    public static void run(String modId, EventBus bus) {
        ModFileScanData scanData = ModList.get().getModFileById(modId).getFile().getScanResult();

        Set<String> ownerClassNames = new LinkedHashSet<>();
        for (ModFileScanData.AnnotationData data : scanData.getAnnotations()) {
            if (data.targetType() != ElementType.METHOD || !SUBSCRIBE_EVENT.equals(data.annotationType())) {
                continue;
            }
            ownerClassNames.add(data.clazz().getClassName());
        }

        int discovered = 0;
        for (String className : ownerClassNames) {
            try {
                Class<?> owner = Class.forName(className, true, EventListenerDiscovery.class.getClassLoader());
                discovered += bus.register(owner);
            } catch (ClassNotFoundException e) {
                EngineLog.channel("Events").warn("[{}] Failed to load @SubscribeEvent owner {}: {}", modId, className, e.toString());
            }
        }

        EngineLog.channel("Events").info(
                "[{}] @SubscribeEvent discovered {} static listener(s) across {} class(es)",
                modId, discovered, ownerClassNames.size());
    }
}

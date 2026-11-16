package com.dimalab.storymodengine.common.runtime;

import com.dimalab.storymodengine.api.runtime.SmeRuntimeDomain;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.ModFileScanData;

import java.lang.annotation.ElementType;
import java.lang.reflect.Field;
import java.util.LinkedHashSet;
import java.util.Set;

public final class SmeDomainDiscovery {

    private static final org.objectweb.asm.Type ANNOTATION = org.objectweb.asm.Type.getType(SmeRuntimeDomain.class);

    private SmeDomainDiscovery() {
    }

    public static int run(boolean client) {
        Set<String> classes = new LinkedHashSet<>();
        for (ModFileScanData scan : ModList.get().getAllScanData()) {
            for (ModFileScanData.AnnotationData data : scan.getAnnotations()) {
                if (data.targetType() != ElementType.TYPE || !ANNOTATION.equals(data.annotationType())) continue;
                Object flag = data.annotationData().get("client");
                boolean isClient = flag instanceof Boolean value && value;
                if (isClient == client) classes.add(data.clazz().getClassName());
            }
        }
        int registered = 0;
        for (String name : classes) {
            try {
                Class<?> type = Class.forName(name, true, SmeDomainDiscovery.class.getClassLoader());
                Object instance = instance(type);
                if (instance instanceof SmeReloadDomain domain) {
                    SmeRuntime.INSTANCE.register(domain);
                    registered++;
                } else {
                    EngineLog.channel("Runtime").warn("@SmeRuntimeDomain on {} - the class does not implement SmeReloadDomain", name);
                }
            } catch (Throwable e) {
                EngineLog.channel("Runtime").warn("Domain {} not loaded: {}", name, e.toString());
            }
        }
        return registered;
    }

    private static Object instance(Class<?> type) throws ReflectiveOperationException {
        try {
            Field field = type.getField("INSTANCE");
            return field.get(null);
        } catch (NoSuchFieldException e) {
            return type.getDeclaredConstructor().newInstance();
        }
    }
}

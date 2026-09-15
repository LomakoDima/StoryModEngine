package com.dimalab.storymodengine.client.ui;

import com.dimalab.storymodengine.api.ui.annotation.UiHud;
import com.dimalab.storymodengine.api.ui.annotation.UiScreen;
import com.dimalab.storymodengine.client.ui.hud.UiHudDefinition;
import com.dimalab.storymodengine.client.ui.hud.UiHudRegistry;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.ModFileScanData;

import java.lang.annotation.Annotation;
import java.lang.annotation.ElementType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Finds every {@code @UiScreen} and {@code @UiHud} zero-arg function in one mod's own jar via Forge's {@code
 * ModFileScanData} — byte-for-byte the same shape {@code StoryCommandDiscovery} already uses for
 * {@code @StoryCommand}, just targeting these annotations instead. A Kotlin top-level function
 * compiles to a real {@code public static} method on an auto-generated {@code <FileName>Kt} class,
 * so it is discoverable and invokable through ordinary Java reflection with no special-casing.
 */
public final class UiScreenDiscovery {

    private static final org.objectweb.asm.Type UI_SCREEN = org.objectweb.asm.Type.getType(UiScreen.class);
    private static final org.objectweb.asm.Type UI_HUD = org.objectweb.asm.Type.getType(UiHud.class);

    private UiScreenDiscovery() {
    }

    public static void run(String modId) {
        ModFileScanData scanData = ModList.get().getModFileById(modId).getFile().getScanResult();

        Set<String> ownerClassNames = new LinkedHashSet<>();
        for (ModFileScanData.AnnotationData data : scanData.getAnnotations()) {
            if (data.targetType() != ElementType.METHOD
                    || !(UI_SCREEN.equals(data.annotationType()) || UI_HUD.equals(data.annotationType()))) {
                continue;
            }
            ownerClassNames.add(data.clazz().getClassName());
        }

        int[] counts = new int[2];
        for (String className : ownerClassNames) {
            try {
                Class<?> owner = Class.forName(className, true, UiScreenDiscovery.class.getClassLoader());
                bindAll(owner, counts);
            } catch (ClassNotFoundException e) {
                EngineLog.channel("Ui").warn("[{}] Failed to load @UiScreen/@UiHud owner {}: {}", modId, className, e.toString());
            }
        }
        EngineLog.channel("Ui").info("[{}] discovered {} @UiScreen screen(s) and {} @UiHud overlay(s)", modId, counts[0], counts[1]);
    }

    private static void bindAll(Class<?> owner, int[] counts) {
        for (Method method : owner.getDeclaredMethods()) {
            if (method.isAnnotationPresent(UiScreen.class)) {
                Object definition = invoke(owner, method, UiScreen.class, UiScreenDefinition.class);
                if (definition != null) {
                    UiScreenRegistry.register((UiScreenDefinition) definition);
                    counts[0]++;
                }
            } else if (method.isAnnotationPresent(UiHud.class)) {
                Object definition = invoke(owner, method, UiHud.class, UiHudDefinition.class);
                if (definition != null) {
                    UiHudRegistry.register((UiHudDefinition) definition);
                    counts[1]++;
                }
            }
        }
    }

    /** Calls one annotated function, or returns null with a warning when its shape is wrong or it throws. */
    private static Object invoke(Class<?> owner, Method method, Class<? extends Annotation> annotation, Class<?> returnType) {
        String name = "@" + annotation.getSimpleName();
        if (!Modifier.isStatic(method.getModifiers()) || !Modifier.isPublic(method.getModifiers())) {
            warn(name, owner, method, "must be public static");
            return null;
        }
        if (method.getParameterCount() != 0) {
            warn(name, owner, method, "must take no parameters");
            return null;
        }
        if (method.getReturnType() != returnType) {
            warn(name, owner, method, "must return " + returnType.getSimpleName());
            return null;
        }
        try {
            return method.invoke(null);
        } catch (ReflectiveOperationException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            EngineLog.channel("Ui").warn("Failed to invoke {} {}.{}: {}", name, owner.getSimpleName(), method.getName(), cause.toString());
            for (StackTraceElement element : cause.getStackTrace()) {
                EngineLog.channel("Ui").warn("    at {}", element);
                if (element.getClassName().startsWith("com.dimalab.storymodengine")
                        && !element.getClassName().startsWith("com.dimalab.storymodengine.client.ui.UiScreenDiscovery")) {
                    break;
                }
            }
            return null;
        }
    }

    private static void warn(String annotation, Class<?> owner, Method method, String reason) {
        EngineLog.channel("Ui").warn("Skipping {} {}.{} — {}", annotation, owner.getSimpleName(), method.getName(), reason);
    }
}

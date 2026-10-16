package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.client.model.gpu.InstancedShader;

import java.lang.reflect.Method;

public final class IrisCompat {

    private static final Method GET_INSTANCE;
    private static final Method IS_SHADER_PACK_IN_USE;
    private static final Method IS_RENDERING_SHADOW_PASS;

    static {
        Method getInstance = null;
        Method isShaderPackInUse = null;
        Method isRenderingShadowPass = null;
        try {
            Class<?> irisApi = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            getInstance = irisApi.getMethod("getInstance");
            isShaderPackInUse = irisApi.getMethod("isShaderPackInUse");
            isRenderingShadowPass = irisApi.getMethod("isRenderingShadowPass");
        } catch (ReflectiveOperationException e) {
        }
        GET_INSTANCE = getInstance;
        IS_SHADER_PACK_IN_USE = isShaderPackInUse;
        IS_RENDERING_SHADOW_PASS = isRenderingShadowPass;
    }

    private static long cachedFrame = -1L;
    private static boolean cachedResult = false;

    private IrisCompat() {
    }

    public static boolean isLoaded() {
        return GET_INSTANCE != null;
    }

    public static boolean isShaderPackActive() {
        if (GET_INSTANCE == null) {
            return false;
        }
        long frame = RenderFrameClock.currentFrame();
        if (frame != cachedFrame) {
            cachedFrame = frame;
            cachedResult = computeActive();
        }
        return cachedResult;
    }

    private static boolean computeActive() {
        try {
            Object instance = GET_INSTANCE.invoke(null);
            return (boolean) IS_SHADER_PACK_IN_USE.invoke(instance);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    public static boolean hasReadyOverride() {
        return InstancedShader.hasActiveOverride();
    }

    public static boolean isRenderingShadowPass() {
        if (GET_INSTANCE == null || IS_RENDERING_SHADOW_PASS == null) {
            return false;
        }
        try {
            Object instance = GET_INSTANCE.invoke(null);
            return (boolean) IS_RENDERING_SHADOW_PASS.invoke(instance);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}

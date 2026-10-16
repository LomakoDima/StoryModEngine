package com.dimalab.storymodengine.client.gpu;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;
import org.lwjgl.opengl.GLCapabilities;

import java.util.ArrayList;
import java.util.List;

public final class SmeGpuCaps {

    public enum Tier { COMPUTE, TRANSFORM_FEEDBACK, CPU }

    private static boolean detected;
    private static boolean compute;
    private static boolean bufferStorage;
    private static boolean multiDrawIndirect;
    private static boolean timerQuery;
    private static int glMajor;
    private static int glMinor;
    private static String version = "?";
    private static String renderer = "?";
    private static String vendor = "?";
    private static int maxGroupX;
    private static int maxInvocations;
    private static long maxStorageBlock;
    private static int maxStorageBindings;
    private static String disabledReason;

    private SmeGpuCaps() {
    }

    public static void ensureDetected() {
        if (detected) return;
        if (!RenderSystem.isOnRenderThread()) return;
        detected = true;
        try {
            GLCapabilities caps = GL.getCapabilities();
            glMajor = GL11.glGetInteger(GL30.GL_MAJOR_VERSION);
            glMinor = GL11.glGetInteger(GL30.GL_MINOR_VERSION);
            version = String.valueOf(GL11.glGetString(GL11.GL_VERSION));
            renderer = String.valueOf(GL11.glGetString(GL11.GL_RENDERER));
            vendor = String.valueOf(GL11.glGetString(GL11.GL_VENDOR));
            compute = caps.OpenGL43;
            bufferStorage = caps.OpenGL44 || caps.GL_ARB_buffer_storage;
            multiDrawIndirect = caps.OpenGL43 || caps.GL_ARB_multi_draw_indirect;
            timerQuery = caps.OpenGL33 || caps.GL_ARB_timer_query;
            if (compute) {
                maxGroupX = GL43.glGetIntegeri(GL43.GL_MAX_COMPUTE_WORK_GROUP_COUNT, 0);
                maxInvocations = GL11.glGetInteger(GL43.GL_MAX_COMPUTE_WORK_GROUP_INVOCATIONS);
                maxStorageBlock = GL43.glGetInteger64(GL43.GL_MAX_SHADER_STORAGE_BLOCK_SIZE);
                maxStorageBindings = GL11.glGetInteger(GL43.GL_MAX_SHADER_STORAGE_BUFFER_BINDINGS);
                if (maxStorageBindings < 8) {
                    compute = false;
                    disabledReason = "мало SSBO-биндингов: " + maxStorageBindings;
                }
            } else {
                disabledReason = "контекст GL " + glMajor + "." + glMinor + " без 4.3";
            }
            GL11.glGetError();
        } catch (Throwable e) {
            compute = false;
            disabledReason = "ошибка определения: " + e;
        }
        EngineLog.channel("GPU").info("SmeGpuCaps: GL {} | {} | {} | compute={} storage={} indirect={} | уровень {}",
                version, renderer, vendor, compute, bufferStorage, multiDrawIndirect, tier());
    }

    public static boolean computeSupported() {
        ensureDetected();
        return compute;
    }

    public static boolean computeAvailable() {
        return computeSupported() && GpuConfig.compute() != GpuConfig.Compute.OFF;
    }

    public static boolean bufferStorage() {
        ensureDetected();
        return bufferStorage;
    }

    public static boolean multiDrawIndirect() {
        ensureDetected();
        return multiDrawIndirect;
    }

    public static boolean timerQuery() {
        ensureDetected();
        return timerQuery;
    }

    public static long maxStorageBlock() {
        ensureDetected();
        return maxStorageBlock;
    }

    public static int maxGroupX() {
        ensureDetected();
        return maxGroupX;
    }

    public static String glVersion() {
        ensureDetected();
        return glMajor + "." + glMinor;
    }

    public static String renderer() {
        ensureDetected();
        return renderer;
    }

    public static Tier tier() {
        if (compute && GpuConfig.compute() != GpuConfig.Compute.OFF) return Tier.COMPUTE;
        return Tier.TRANSFORM_FEEDBACK;
    }

    public static String computeUnavailableReason() {
        ensureDetected();
        if (!compute) return disabledReason == null ? "нет GL 4.3" : disabledReason;
        if (GpuConfig.compute() == GpuConfig.Compute.OFF) return "выключено в настройках";
        return null;
    }

    public static List<String> lines() {
        ensureDetected();
        List<String> out = new ArrayList<>();
        out.add("GL " + version + " (" + glMajor + "." + glMinor + ")");
        out.add(renderer + " · " + vendor);
        out.add("Уровень: " + tier() + (computeUnavailableReason() == null ? "" : " — " + computeUnavailableReason()));
        if (compute) {
            out.add("Compute: группы до " + maxGroupX + ", потоков в группе до " + maxInvocations
                    + ", SSBO до " + (maxStorageBlock / (1024 * 1024)) + " МБ, биндингов " + maxStorageBindings);
        }
        out.add("buffer_storage=" + bufferStorage + " multi_draw_indirect=" + multiDrawIndirect + " timer_query=" + timerQuery);
        return out;
    }
}

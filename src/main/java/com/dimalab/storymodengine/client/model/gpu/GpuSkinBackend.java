package com.dimalab.storymodengine.client.model.gpu;

import com.dimalab.storymodengine.client.gpu.ComputeProgram;
import com.dimalab.storymodengine.client.gpu.GpuConfig;
import com.dimalab.storymodengine.client.gpu.GpuStats;
import com.dimalab.storymodengine.client.gpu.SmeGpuCaps;
import com.dimalab.storymodengine.common.logging.EngineLog;
import org.lwjgl.opengl.GL11;

import java.util.Map;

public final class GpuSkinBackend {

    private static final String SUBSYSTEM = "Скиннинг";
    private static final int VERIFIED_DISPATCHES = 4;

    private static ComputeProgram program;
    private static int programGeneration = -1;
    private static boolean failed;
    private static int failedGeneration = -1;
    private static int verified;

    private GpuSkinBackend() {
    }

    public static boolean useCompute() {
        if (failed && failedGeneration != ComputeProgram.generation()) {
            failed = false;
            verified = 0;
        }
        GpuConfig.Skinning mode = GpuConfig.skinning();
        if (mode == GpuConfig.Skinning.TRANSFORM_FEEDBACK) {
            GpuStats.choose(SUBSYSTEM, "TRANSFORM_FEEDBACK", "выбрано в настройках");
            return false;
        }
        if (!SmeGpuCaps.computeAvailable()) {
            GpuStats.choose(SUBSYSTEM, "TRANSFORM_FEEDBACK", SmeGpuCaps.computeUnavailableReason());
            return false;
        }
        if (failed) return false;
        GpuStats.choose(SUBSYSTEM, "COMPUTE", "");
        return true;
    }

    static ComputeProgram program() {
        if (program == null || programGeneration != ComputeProgram.generation()) {
            program = ComputeProgram.load(ComputeProgram.path("gltf_skin_morph.comp"), Map.of());
            programGeneration = ComputeProgram.generation();
        }
        return program;
    }

    static boolean verifying() {
        return verified < VERIFIED_DISPATCHES;
    }

    static void clearErrors() {
        for (int i = 0; i < 16 && GL11.glGetError() != GL11.GL_NO_ERROR; i++) {
        }
    }

    static void verify() {
        int error = GL11.glGetError();
        verified++;
        if (error != GL11.GL_NO_ERROR) failed(new IllegalStateException("GL error 0x" + Integer.toHexString(error) + " после dispatch"));
    }

    static void failed(Throwable error) {
        failed = true;
        failedGeneration = ComputeProgram.generation();
        EngineLog.channel("GPU").error("Compute skinning disabled, falling back to transform feedback", error);
        GpuStats.choose(SUBSYSTEM, "TRANSFORM_FEEDBACK", "compute failed: " + error.getMessage());
    }
}

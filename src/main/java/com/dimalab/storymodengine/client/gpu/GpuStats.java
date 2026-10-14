package com.dimalab.storymodengine.client.gpu;

import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class GpuStats {

    public record Choice(String tier, String reason) {
    }

    private static final Map<String, Choice> CHOICES = new LinkedHashMap<>();

    private GpuStats() {
    }

    public static void choose(String subsystem, String tier, String reason) {
        Choice next = new Choice(tier, reason);
        Choice previous = CHOICES.put(subsystem, next);
        if (!Objects.equals(previous, next)) {
            EngineLog.channel("GPU").info("{}: {}{}", subsystem, tier, reason == null || reason.isEmpty() ? "" : " — " + reason);
        }
    }

    public static Map<String, Choice> choices() {
        return CHOICES;
    }

    public static List<String> lines() {
        List<String> out = new ArrayList<>(SmeGpuCaps.lines());
        GpuConfig.ensureLoaded();
        out.add("Настройки: compute=" + GpuConfig.compute() + " vfx=" + GpuConfig.vfx() + " skinning=" + GpuConfig.skinning());
        CHOICES.forEach((name, choice) -> out.add("  " + name + ": " + choice.tier()
                + (choice.reason() == null || choice.reason().isEmpty() ? "" : " (" + choice.reason() + ")")));
        out.add("Dispatch за кадр: " + GpuDispatch.dispatchesLastFrame());
        GpuDispatch.timings().forEach((label, ms) -> out.add(String.format("  %s: %.3f мс GPU", label, ms)));
        ComputeProgram.failures().forEach((key, error) -> out.add("  ✖ " + key + ": " + error));
        return out;
    }
}

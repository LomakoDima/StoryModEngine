package com.dimalab.storymodengine.client.gpu;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public final class GpuConfig {

    public enum Compute { AUTO, OFF }

    public enum Vfx { AUTO, CPU }

    public enum Skinning { AUTO, COMPUTE, TRANSFORM_FEEDBACK }

    private static Compute compute = Compute.AUTO;
    private static Vfx vfx = Vfx.AUTO;
    private static Skinning skinning = Skinning.AUTO;
    private static boolean loaded;
    private static int version;

    private GpuConfig() {
    }

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("storymodengine").resolve("gpu.json");
    }

    public static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        Path file = file();
        if (!Files.exists(file)) {
            save();
            return;
        }
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            compute = parse(Compute.class, root, "compute", Compute.AUTO);
            vfx = parse(Vfx.class, root, "vfx", Vfx.AUTO);
            skinning = parse(Skinning.class, root, "skinning", Skinning.AUTO);
        } catch (Exception e) {
            EngineLog.channel("GPU").warn("gpu.json не разобран, используются значения по умолчанию: {}", e.toString());
        }
    }

    private static <E extends Enum<E>> E parse(Class<E> type, JsonObject root, String key, E fallback) {
        if (!root.has(key)) return fallback;
        try {
            return Enum.valueOf(type, root.get(key).getAsString().trim().toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            return fallback;
        }
    }

    public static synchronized void save() {
        try {
            JsonObject root = new JsonObject();
            root.addProperty("compute", compute.name().toLowerCase(Locale.ROOT));
            root.addProperty("vfx", vfx.name().toLowerCase(Locale.ROOT));
            root.addProperty("skinning", skinning.name().toLowerCase(Locale.ROOT));
            Path file = file();
            Files.createDirectories(file.getParent());
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(root));
        } catch (Exception e) {
            EngineLog.channel("GPU").warn("gpu.json не сохранён: {}", e.toString());
        }
    }

    public static Compute compute() {
        ensureLoaded();
        return compute;
    }

    public static Vfx vfx() {
        ensureLoaded();
        return vfx;
    }

    public static Skinning skinning() {
        ensureLoaded();
        return skinning;
    }

    public static int version() {
        return version;
    }

    public static void setCompute(Compute value) {
        ensureLoaded();
        compute = value;
        changed();
    }

    public static void setVfx(Vfx value) {
        ensureLoaded();
        vfx = value;
        changed();
    }

    public static void setSkinning(Skinning value) {
        ensureLoaded();
        skinning = value;
        changed();
    }

    private static void changed() {
        version++;
        save();
        EngineLog.channel("GPU").info("Настройки GPU: compute={}, vfx={}, skinning={}", compute, vfx, skinning);
    }
}

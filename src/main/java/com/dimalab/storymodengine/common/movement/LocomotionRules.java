package com.dimalab.storymodengine.common.movement;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.file.Files;
import java.nio.file.Path;

public record LocomotionRules(boolean mantleEnabled, boolean vaultEnabled, float maxMantleHeight) {

    public static final LocomotionRules DEFAULT = new LocomotionRules(true, true, 2.0f);
    public static final float HEIGHT_LIMIT = 2.0f;

    private static LocomotionRules loaded;

    public static LocomotionRules server() {
        if (loaded == null) {
            loaded = load();
        }
        return loaded;
    }

    public static void reload() {
        loaded = null;
    }

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("storymodengine").resolve("locomotion-server.json");
    }

    private static LocomotionRules load() {
        Path file = file();
        try {
            if (!Files.exists(file)) {
                save(file, DEFAULT);
                return DEFAULT;
            }
            JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            boolean mantle = !json.has("mantleEnabled") || json.get("mantleEnabled").getAsBoolean();
            boolean vault = !json.has("vaultEnabled") || json.get("vaultEnabled").getAsBoolean();
            float height = json.has("maxMantleHeight") ? json.get("maxMantleHeight").getAsFloat() : DEFAULT.maxMantleHeight;
            return new LocomotionRules(mantle, vault, Math.max(0.5f, Math.min(HEIGHT_LIMIT, height)));
        } catch (Exception e) {
            EngineLog.channel("Locomotion").warn("Не удалось прочитать {}: {} — используются значения по умолчанию", file, e.toString());
            return DEFAULT;
        }
    }

    private static void save(Path file, LocomotionRules rules) {
        try {
            JsonObject json = new JsonObject();
            json.addProperty("mantleEnabled", rules.mantleEnabled);
            json.addProperty("vaultEnabled", rules.vaultEnabled);
            json.addProperty("maxMantleHeight", rules.maxMantleHeight);
            Files.createDirectories(file.getParent());
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(json));
        } catch (Exception e) {
            EngineLog.channel("Locomotion").warn("Не удалось записать {}: {}", file, e.toString());
        }
    }
}

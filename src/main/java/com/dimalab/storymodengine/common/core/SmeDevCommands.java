package com.dimalab.storymodengine.common.core;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.file.Files;
import java.nio.file.Path;

public final class SmeDevCommands {

    public static final String PROPERTY = "storymodengine.devCommands";

    private static volatile Boolean cached;

    private SmeDevCommands() {
    }

    public static boolean enabled() {
        Boolean value = cached;
        if (value == null) {
            value = compute();
            cached = value;
        }
        return value;
    }

    public static Path configFile() {
        return FMLPaths.CONFIGDIR.get().resolve("storymodengine").resolve("dev.json");
    }

    private static boolean compute() {
        if (!FMLEnvironment.production) {
            return true;
        }
        if (Boolean.getBoolean(PROPERTY)) {
            return true;
        }
        try {
            Path file = configFile();
            if (Files.isRegularFile(file)) {
                JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                JsonElement flag = json.get("devCommands");
                return flag != null && flag.getAsBoolean();
            }
        } catch (Exception e) {
            EngineLog.channel("Core").warn("Could not read {}: {}", configFile(), e.toString());
        }
        return false;
    }
}

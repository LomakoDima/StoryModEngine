package com.dimalab.storymodengine.common.item;

import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.forgespi.language.IModFileInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public final class ItemDefinitionLoader {

    public static final String PROJECT_PACK = "SME Project";

    private ItemDefinitionLoader() {
    }

    public static Map<ResourceLocation, ItemDefinition> loadAtStartup() {
        Map<ResourceLocation, ItemDefinition> found = new LinkedHashMap<>();
        for (IModFileInfo info : ModList.get().getModFiles()) {
            try {
                Path data = info.getFile().findResource("data");
                scanDataRoot(data, found);
            } catch (Exception e) {
                EngineLog.channel("Items").warn("Не удалось просмотреть {}: {}", info.getFile().getFileName(), e.toString());
            }
        }
        if (FMLEnvironment.dist == Dist.CLIENT) {
            scanDataRoot(projectDataRoot(), found);
        }
        return found;
    }

    public static Path projectDataRoot() {
        return FMLPaths.GAMEDIR.get().resolve("resourcepacks").resolve(PROJECT_PACK).resolve("data");
    }

    public static void scanDataRoot(Path data, Map<ResourceLocation, ItemDefinition> out) {
        if (data == null || !Files.isDirectory(data)) return;
        try (Stream<Path> namespaces = Files.list(data)) {
            for (Path namespace : namespaces.toList()) {
                Path folder = namespace.resolve(ItemDefinitions.FOLDER);
                if (!Files.isDirectory(folder)) continue;
                String ns = namespace.getFileName().toString().replace("/", "");
                try (Stream<Path> files = Files.walk(folder)) {
                    for (Path file : files.filter(p -> p.toString().endsWith(".json") && Files.isRegularFile(p)).toList()) {
                        String relative = relative(folder, file);
                        ResourceLocation id = ResourceLocation.tryBuild(ns, relative.substring(0, relative.length() - ".json".length()));
                        if (id == null) {
                            EngineLog.channel("Items").warn("Некорректное имя файла предмета: {}", file);
                            continue;
                        }
                        try {
                            out.put(id, ItemDefinition.parse(id, Files.readString(file)));
                        } catch (Exception e) {
                            EngineLog.channel("Items").warn("Предмет {} не прочитан: {}", id, e.toString());
                        }
                    }
                }
            }
        } catch (IOException e) {
            EngineLog.channel("Items").warn("Не удалось прочитать {}: {}", data, e.toString());
        }
    }

    private static String relative(Path root, Path file) {
        List<String> parts = new ArrayList<>();
        for (Path part : root.relativize(file)) parts.add(part.toString().replace("/", ""));
        return String.join("/", parts);
    }
}

package com.dimalab.storymodengine.common.model.gltf;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class ExternalModelIO {

    public static final String PROJECT_PACK = "SME Project";

    private static final List<Path> ROOTS = List.of(
            FMLPaths.GAMEDIR.get().resolve("storymodengine").resolve("assets").normalize(),
            FMLPaths.GAMEDIR.get().resolve("resourcepacks").resolve(PROJECT_PACK).resolve("assets").normalize());

    private ExternalModelIO() {
    }

    public static byte[] read(ResourceLocation location) {
        Path candidate = find(location);
        if (candidate == null) {
            return null;
        }
        try {
            return Files.readAllBytes(candidate);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException("could not read external model file " + candidate, e);
        }
    }

    public static boolean exists(ResourceLocation location) {
        return find(location) != null;
    }

    public static String stamp(ResourceLocation location) {
        Path candidate = find(location);
        if (candidate == null) {
            return null;
        }
        try {
            return candidate + "|" + Files.getLastModifiedTime(candidate).toMillis() + "|" + Files.size(candidate);
        } catch (IOException e) {
            return null;
        }
    }

    private static Path find(ResourceLocation location) {
        for (Path root : ROOTS) {
            Path candidate = root.resolve(location.getNamespace()).resolve(location.getPath()).normalize();
            if (candidate.startsWith(root) && Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return null;
    }
}

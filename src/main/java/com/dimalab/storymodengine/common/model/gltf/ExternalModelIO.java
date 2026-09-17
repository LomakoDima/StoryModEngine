package com.dimalab.storymodengine.common.model.gltf;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ExternalModelIO {

    private static final Path ROOT = FMLPaths.GAMEDIR.get().resolve("storymodengine").resolve("assets").normalize();

    private ExternalModelIO() {
    }

    public static byte[] read(ResourceLocation location) {
        Path candidate = resolve(location);
        if (candidate == null || !Files.isRegularFile(candidate)) {
            return null;
        }
        try {
            return Files.readAllBytes(candidate);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException("could not read external model file " + candidate, e);
        }
    }

    public static boolean exists(ResourceLocation location) {
        Path candidate = resolve(location);
        return candidate != null && Files.isRegularFile(candidate);
    }

    private static Path resolve(ResourceLocation location) {
        Path candidate = ROOT.resolve(location.getNamespace()).resolve(location.getPath()).normalize();
        return candidate.startsWith(ROOT) ? candidate : null;
    }
}

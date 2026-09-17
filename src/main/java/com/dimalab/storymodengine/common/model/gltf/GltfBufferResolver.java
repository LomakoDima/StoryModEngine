package com.dimalab.storymodengine.common.model.gltf;

import com.dimalab.storymodengine.api.model.ModelFormatException;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

public final class GltfBufferResolver {

    private final GltfDocument document;
    private final byte[] glbBinChunk;
    private final ResourceManager resourceManager;
    private final ResourceLocation modelLocation;
    private final Map<Integer, byte[]> cache = new HashMap<>();

    public GltfBufferResolver(GltfDocument document, byte[] glbBinChunk, ResourceManager resourceManager, ResourceLocation modelLocation) {
        this.document = document;
        this.glbBinChunk = glbBinChunk;
        this.resourceManager = resourceManager;
        this.modelLocation = modelLocation;
    }

    public byte[] resolve(int bufferIndex) {
        return cache.computeIfAbsent(bufferIndex, this::resolveUncached);
    }

    private byte[] resolveUncached(int bufferIndex) {
        GltfDocument.GltfBuffer buffer = document.buffers.get(bufferIndex);
        if (buffer.uri == null) {
            if (glbBinChunk == null) {
                throw new ModelFormatException(modelLocation, "buffer " + bufferIndex + " has no uri and this is not a GLB file with a BIN chunk");
            }
            return glbBinChunk;
        }
        if (buffer.uri.startsWith("data:")) {
            return decodeDataUri(buffer.uri);
        }
        return readSibling(buffer.uri);
    }

    public byte[] readSibling(String relativePath) {
        ResourceLocation siblingLocation = siblingOf(modelLocation, relativePath);
        byte[] external = ExternalModelIO.read(siblingLocation);
        if (external != null) {
            return external;
        }
        if (resourceManager == null) {
            return readFromClasspath(siblingLocation, relativePath);
        }
        try (InputStream in = resourceManager.open(siblingLocation)) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new ModelFormatException(modelLocation, "could not read referenced file '" + relativePath + "' (looked for " + siblingLocation + ")", e);
        }
    }

    private byte[] readFromClasspath(ResourceLocation siblingLocation, String relativePath) {
        String path = "/assets/" + siblingLocation.getNamespace() + "/" + siblingLocation.getPath();
        try (InputStream in = GltfBufferResolver.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new ModelFormatException(modelLocation, "could not read referenced file '" + relativePath + "' from the classpath (looked for " + path + ")");
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new ModelFormatException(modelLocation, "could not read referenced file '" + relativePath + "' from the classpath", e);
        }
    }

    private byte[] decodeDataUri(String uri) {
        int comma = uri.indexOf(',');
        if (comma < 0 || !uri.substring(0, comma).contains(";base64")) {
            throw new ModelFormatException(modelLocation, "unsupported data URI (only base64 is supported): " + uri.substring(0, Math.min(uri.length(), 40)));
        }
        return Base64.getDecoder().decode(uri.substring(comma + 1));
    }

    public static ResourceLocation siblingOf(ResourceLocation modelLocation, String relativePath) {
        String path = modelLocation.getPath();
        int lastSlash = path.lastIndexOf('/');
        String directory = lastSlash >= 0 ? path.substring(0, lastSlash + 1) : "";
        return new ResourceLocation(modelLocation.getNamespace(), normalize(directory + relativePath));
    }

    private static String normalize(String path) {
        Deque<String> segments = new ArrayDeque<>();
        for (String segment : path.split("/")) {
            if (segment.isEmpty() || segment.equals(".")) {
                continue;
            }
            if (segment.equals("..") && !segments.isEmpty()) {
                segments.removeLast();
            } else {
                segments.addLast(segment);
            }
        }
        return String.join("/", segments);
    }
}

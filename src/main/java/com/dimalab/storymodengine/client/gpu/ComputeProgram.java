package com.dimalab.storymodengine.client.gpu;

import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL43;

import java.io.BufferedReader;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class ComputeProgram {

    private static final Map<String, ComputeProgram> CACHE = new HashMap<>();
    private static final Map<String, String> FAILURES = new LinkedHashMap<>();
    private static int generation;

    private final String key;
    private final int id;
    private final int localSizeX;
    private final Map<String, Integer> uniforms = new HashMap<>();

    private ComputeProgram(String key, int id) {
        this.key = key;
        this.id = id;
        int[] size = new int[3];
        GL20.glGetProgramiv(id, GL43.GL_COMPUTE_WORK_GROUP_SIZE, size);
        this.localSizeX = Math.max(1, size[0]);
    }

    public static int generation() {
        return generation;
    }

    public static Map<String, String> failures() {
        return FAILURES;
    }

    public static ComputeProgram load(ResourceLocation source, Map<String, String> defines) {
        String key = source + "|" + defines;
        ComputeProgram cached = CACHE.get(key);
        if (cached != null) return cached;
        String text = preprocess(read(source), defines, new HashSet<>(), true);
        return compile(key, text);
    }

    public static ComputeProgram fromSource(String key, String source, Map<String, String> defines) {
        String fullKey = "generated|" + key + "|" + defines;
        ComputeProgram cached = CACHE.get(fullKey);
        if (cached != null) return cached;
        return compile(fullKey, preprocess(source, defines, new HashSet<>(), true));
    }

    private static ComputeProgram compile(String key, String text) {
        if (!SmeGpuCaps.computeSupported()) throw new GpuShaderException(key, "compute недоступен: " + SmeGpuCaps.computeUnavailableReason());
        int shader = GL20.glCreateShader(GL43.GL_COMPUTE_SHADER);
        GL20.glShaderSource(shader, text);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == 0) {
            String log = GL20.glGetShaderInfoLog(shader);
            GL20.glDeleteShader(shader);
            throw fail(key, "не скомпилирован:\n" + log + "\n" + numbered(text));
        }
        int program = GL20.glCreateProgram();
        GL20.glAttachShader(program, shader);
        GL20.glLinkProgram(program);
        GL20.glDetachShader(program, shader);
        GL20.glDeleteShader(shader);
        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == 0) {
            String log = GL20.glGetProgramInfoLog(program);
            GL20.glDeleteProgram(program);
            throw fail(key, "не слинкован:\n" + log);
        }
        ComputeProgram compiled = new ComputeProgram(key, program);
        CACHE.put(key, compiled);
        FAILURES.remove(key);
        EngineLog.channel("GPU").debug("Compute-программа {} собрана (id {}, local_size_x {})", key, program, compiled.localSizeX);
        return compiled;
    }

    private static GpuShaderException fail(String key, String message) {
        FAILURES.put(key, message.lines().findFirst().orElse(message));
        EngineLog.channel("GPU").error("Compute-шейдер {} {}", key, message);
        return new GpuShaderException(key, message);
    }

    private static String numbered(String text) {
        String[] lines = text.split("\n", -1);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.length; i++) out.append(String.format("%4d| %s%n", i + 1, lines[i]));
        return out.toString();
    }

    private static String read(ResourceLocation source) {
        try (BufferedReader reader = Minecraft.getInstance().getResourceManager().openAsReader(source)) {
            return reader.lines().collect(Collectors.joining("\n"));
        } catch (Exception e) {
            throw fail(source.toString(), "не прочитан: " + e);
        }
    }

    public static ResourceLocation path(String id) {
        ResourceLocation location = ResourceLocation.tryParse(id.contains(":") ? id : "storymodengine:" + id);
        if (location == null) throw new GpuShaderException(id, "неверный id");
        if (location.getPath().startsWith("shaders/")) return location;
        return new ResourceLocation(location.getNamespace(), "shaders/compute/" + location.getPath());
    }

    private static String preprocess(String text, Map<String, String> defines, Set<String> included, boolean root) {
        StringBuilder out = new StringBuilder();
        boolean versionSeen = false;
        for (String line : text.split("\n", -1)) {
            String trimmed = line.trim();
            if (trimmed.startsWith("#version")) {
                if (!root) continue;
                out.append(line).append('\n');
                versionSeen = true;
                defines.forEach((name, value) -> out.append("#define ").append(name).append(' ').append(value).append('\n'));
                continue;
            }
            if (trimmed.startsWith("#include")) {
                int start = trimmed.indexOf('"');
                int end = trimmed.lastIndexOf('"');
                if (start < 0 || end <= start) throw new GpuShaderException(trimmed, "неверный #include");
                ResourceLocation target = path(trimmed.substring(start + 1, end));
                if (included.add(target.toString())) {
                    out.append(preprocess(read(target), Map.of(), included, false)).append('\n');
                }
                continue;
            }
            out.append(line).append('\n');
        }
        if (root && !versionSeen) {
            StringBuilder header = new StringBuilder("#version 430 core\n");
            defines.forEach((name, value) -> header.append("#define ").append(name).append(' ').append(value).append('\n'));
            return header + out.toString();
        }
        return out.toString();
    }

    public static void invalidateAll() {
        for (ComputeProgram program : CACHE.values()) GL20.glDeleteProgram(program.id);
        CACHE.clear();
        FAILURES.clear();
        generation++;
        EngineLog.channel("GPU").info("Compute-программы сброшены для пересборки");
    }

    public int id() {
        return id;
    }

    public String key() {
        return key;
    }

    public int localSizeX() {
        return localSizeX;
    }

    public int uniform(String name) {
        return uniforms.computeIfAbsent(name, n -> GL20.glGetUniformLocation(id, n));
    }

    public void use() {
        GL20.glUseProgram(id);
    }

    public int groupsFor(int count) {
        return Math.max(1, (count + localSizeX - 1) / localSizeX);
    }
}

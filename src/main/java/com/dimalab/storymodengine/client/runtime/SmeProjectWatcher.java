package com.dimalab.storymodengine.client.runtime;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.runtime.SmeChange;
import com.dimalab.storymodengine.common.runtime.SmeRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;

import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

public final class SmeProjectWatcher {

    private static final AtomicBoolean STARTED = new AtomicBoolean(false);
    private static final long OVERFLOW_WINDOW_MILLIS = 10_000L;
    private static final List<String> TEMP_SUFFIXES = List.of(".tmp", ".temp", ".part", ".crdownload", ".download", ".swp", ".swx", ".partial", "~");
    private static final List<String> SYSTEM_FILES = List.of("thumbs.db", "desktop.ini", ".ds_store");

    private static final Set<Path> FILES = ConcurrentHashMap.newKeySet();
    private static final Set<Path> DIRECTORIES = ConcurrentHashMap.newKeySet();

    private static volatile WatchService service;
    private static volatile Thread thread;
    private static volatile boolean running;

    private SmeProjectWatcher() {
    }

    public static void start(Path root) {
        if (!STARTED.compareAndSet(false, true)) {
            return;
        }
        try {
            service = FileSystems.getDefault().newWatchService();
            Map<WatchKey, Path> keys = new ConcurrentHashMap<>();
            registerTree(root, keys, false);
            running = true;
            thread = new Thread(() -> loop(root, keys), "SME project watcher");
            thread.setDaemon(true);
            thread.start();
            EngineLog.channel("Runtime").info("Вотчер проекта следит за {}", root);
        } catch (IOException e) {
            STARTED.set(false);
            EngineLog.channel("Runtime").warn("Не удалось запустить вотчер проекта: {}", e.toString());
        }
    }

    public static void stop() {
        running = false;
        WatchService current = service;
        service = null;
        if (current != null) {
            try {
                current.close();
            } catch (IOException ignored) {
            }
        }
        Thread currentThread = thread;
        thread = null;
        if (currentThread != null) {
            currentThread.interrupt();
        }
        FILES.clear();
        DIRECTORIES.clear();
        STARTED.set(false);
    }

    public static boolean isTemporary(Path file) {
        Path name = file.getFileName();
        if (name == null) {
            return true;
        }
        String lower = name.toString().toLowerCase(Locale.ROOT);
        if (lower.startsWith("~") || lower.startsWith(".~") || lower.startsWith(".#")) {
            return true;
        }
        if (SYSTEM_FILES.contains(lower)) {
            return true;
        }
        for (String suffix : TEMP_SUFFIXES) {
            if (lower.endsWith(suffix)) {
                return true;
            }
        }
        return false;
    }

    private static List<Path> registerTree(Path root, Map<WatchKey, Path> keys, boolean collect) throws IOException {
        List<Path> found = new ArrayList<>();
        if (!Files.exists(root)) {
            return found;
        }
        try (Stream<Path> stream = Files.walk(root)) {
            for (Path path : stream.toList()) {
                if (Files.isDirectory(path)) {
                    register(path, keys);
                } else if (!isTemporary(path)) {
                    FILES.add(path);
                    if (collect) {
                        found.add(path);
                    }
                }
            }
        }
        return found;
    }

    private static void register(Path dir, Map<WatchKey, Path> keys) throws IOException {
        WatchService current = service;
        if (current == null) {
            return;
        }
        DIRECTORIES.add(dir);
        keys.put(dir.register(current, StandardWatchEventKinds.ENTRY_CREATE,
                StandardWatchEventKinds.ENTRY_MODIFY, StandardWatchEventKinds.ENTRY_DELETE), dir);
    }

    private static void loop(Path root, Map<WatchKey, Path> keys) {
        while (running) {
            WatchService current = service;
            if (current == null) {
                return;
            }
            WatchKey key;
            try {
                key = current.take();
            } catch (InterruptedException | ClosedWatchServiceException e) {
                return;
            }
            Path dir = keys.get(key);
            if (dir != null) {
                for (WatchEvent<?> event : key.pollEvents()) {
                    try {
                        handle(root, dir, event, keys);
                    } catch (Exception e) {
                        EngineLog.channel("Runtime").warn("Вотчер: событие {} не обработано: {}", event.context(), e.toString());
                    }
                }
            }
            if (!key.reset()) {
                keys.remove(key);
            }
        }
    }

    private static void handle(Path root, Path dir, WatchEvent<?> event, Map<WatchKey, Path> keys) throws IOException {
        if (event.kind() == StandardWatchEventKinds.OVERFLOW) {
            rescan(root, dir, keys);
            return;
        }
        if (!(event.context() instanceof Path name)) {
            return;
        }
        Path file = dir.resolve(name);
        if (event.kind() == StandardWatchEventKinds.ENTRY_DELETE) {
            if (DIRECTORIES.remove(file)) {
                List<Path> gone = new ArrayList<>();
                for (Path known : FILES) {
                    if (known.startsWith(file)) {
                        gone.add(known);
                    }
                }
                DIRECTORIES.removeIf(known -> known.startsWith(file));
                for (Path known : gone) {
                    FILES.remove(known);
                    submit(root, known, true);
                }
                return;
            }
            if (FILES.remove(file) || !isTemporary(file)) {
                submit(root, file, true);
            }
            return;
        }
        if (Files.isDirectory(file)) {
            if (event.kind() != StandardWatchEventKinds.ENTRY_CREATE) {
                return;
            }
            checkNamespace(root, file);
            for (Path created : registerTree(file, keys, true)) {
                submit(root, created, false);
            }
            return;
        }
        if (isTemporary(file)) {
            return;
        }
        FILES.add(file);
        checkNamespace(root, file);
        submit(root, file, false);
    }

    private static void rescan(Path root, Path dir, Map<WatchKey, Path> keys) throws IOException {
        long since = System.currentTimeMillis() - OVERFLOW_WINDOW_MILLIS;
        for (Path file : registerTree(dir, keys, true)) {
            try {
                if (Files.getLastModifiedTime(file).toMillis() >= since) {
                    submit(root, file, false);
                }
            } catch (IOException ignored) {
            }
        }
        EngineLog.channel("Runtime").warn("Вотчер: переполнение очереди событий в {}, папка пересканирована", root.relativize(dir));
    }

    private static void checkNamespace(Path root, Path path) {
        Path relative;
        try {
            relative = root.relativize(path);
        } catch (IllegalArgumentException e) {
            return;
        }
        if (relative.getNameCount() < 2 || !"assets".equals(relative.getName(0).toString())) {
            return;
        }
        String namespace = relative.getName(1).toString();
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (!minecraft.getResourceManager().getNamespaces().contains(namespace)) {
                EngineLog.channel("Runtime").info("Новое пространство имён «{}» — обновляю список паков без перезагрузки", namespace);
                SmeResourceReloader.INSTANCE.refresh();
            }
        });
    }

    private static void submit(Path root, Path file, boolean deleted) {
        SmeChange change = toChange(root, file, deleted);
        if (change != null) {
            SmeRuntime.INSTANCE.notify(change);
        }
    }

    public static SmeChange toChange(Path root, Path file, boolean deleted) {
        Path relative;
        try {
            relative = root.relativize(file);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (relative.getNameCount() < 3) {
            return null;
        }
        String top = relative.getName(0).toString();
        PackType packType;
        if ("assets".equals(top)) {
            packType = PackType.CLIENT_RESOURCES;
        } else if ("data".equals(top)) {
            packType = PackType.SERVER_DATA;
        } else {
            return null;
        }
        String namespace = relative.getName(1).toString();
        StringBuilder path = new StringBuilder();
        for (int i = 2; i < relative.getNameCount(); i++) {
            if (path.length() > 0) {
                path.append('/');
            }
            path.append(relative.getName(i));
        }
        ResourceLocation id = ResourceLocation.tryParse(namespace + ":" + path);
        if (id == null) {
            return null;
        }
        return new SmeChange(id, packType, file, deleted, System.currentTimeMillis(), null, false);
    }
}

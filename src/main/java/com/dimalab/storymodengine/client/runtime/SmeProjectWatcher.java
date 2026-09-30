package com.dimalab.storymodengine.client.runtime;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.runtime.SmeChange;
import com.dimalab.storymodengine.common.runtime.SmeRuntime;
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
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

public final class SmeProjectWatcher {

    private static final AtomicBoolean STARTED = new AtomicBoolean(false);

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
            Map<WatchKey, Path> keys = new HashMap<>();
            registerTree(root, keys);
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
        Thread current_thread = thread;
        thread = null;
        if (current_thread != null) {
            current_thread.interrupt();
        }
        STARTED.set(false);
    }

    private static void registerTree(Path root, Map<WatchKey, Path> keys) throws IOException {
        if (!Files.exists(root)) {
            return;
        }
        try (Stream<Path> stream = Files.walk(root)) {
            for (Path dir : stream.filter(Files::isDirectory).toList()) {
                register(dir, keys);
            }
        }
    }

    private static void register(Path dir, Map<WatchKey, Path> keys) throws IOException {
        WatchService current = service;
        if (current == null) {
            return;
        }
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
                    if (event.kind() == StandardWatchEventKinds.OVERFLOW) {
                        continue;
                    }
                    Object context = event.context();
                    if (!(context instanceof Path name)) {
                        continue;
                    }
                    Path file = dir.resolve(name);
                    if (Files.isDirectory(file)) {
                        try {
                            registerTree(file, keys);
                        } catch (IOException ignored) {
                        }
                        continue;
                    }
                    submit(root, file, event.kind() == StandardWatchEventKinds.ENTRY_DELETE);
                }
            }
            if (!key.reset()) {
                keys.remove(key);
            }
        }
    }

    private static void submit(Path root, Path file, boolean deleted) {
        SmeChange change = toChange(root, file, deleted);
        if (change != null) {
            SmeRuntime.INSTANCE.notify(change);
        }
    }

    static SmeChange toChange(Path root, Path file, boolean deleted) {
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

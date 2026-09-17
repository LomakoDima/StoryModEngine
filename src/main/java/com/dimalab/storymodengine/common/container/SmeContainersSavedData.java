package com.dimalab.storymodengine.common.container;

import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class SmeContainersSavedData extends SavedData {

    private static final String FILE = "storymodengine_containers";

    private final Map<String, SimpleContainer> containers = new HashMap<>();
    private final Map<String, ListTag> pending = new HashMap<>();

    public static SmeContainersSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(SmeContainersSavedData::load, SmeContainersSavedData::new, FILE);
    }

    private static SmeContainersSavedData load(CompoundTag tag) {
        SmeContainersSavedData data = new SmeContainersSavedData();
        CompoundTag entries = tag.getCompound("Containers");
        for (String key : entries.getAllKeys()) {
            data.pending.put(key, ContainerNbt.list(entries, key));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        CompoundTag entries = new CompoundTag();
        pending.forEach(entries::put);
        containers.forEach((key, container) -> entries.put(key, ContainerNbt.save(container)));
        tag.put("Containers", entries);
        return tag;
    }

    public SimpleContainer container(ContainerDefinition definition, UUID player) {
        String key = definition.perPlayer() ? definition.name() + "/" + player : definition.name();
        SimpleContainer container = containers.get(key);
        if (container != null && container.getContainerSize() == definition.size()) {
            return container;
        }
        SimpleContainer resized = new SimpleContainer(definition.size());
        ListTag saved = container != null ? ContainerNbt.save(container) : pending.remove(key);
        if (saved != null) {
            ContainerNbt.load(resized, saved, lost -> EngineLog.channel("Container")
                    .warn("container '{}' is smaller than its saved contents — {} × {} removed", definition.name(), lost.getCount(), lost.getHoverName().getString()));
        }
        resized.addListener(changed -> setDirty());
        containers.put(key, resized);
        setDirty();
        return resized;
    }
}

package com.dimalab.storymodengine.common.editor.scene;

import com.dimalab.storymodengine.common.StoryModEngine;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class EditorSceneStore {

    public static final int MAX_ENTITIES = 512;
    private static final int MAX_STORES = 256;

    private static final Map<UUID, LinkedHashMap<Integer, List<CompoundTag>>> STORES = new HashMap<>();

    private EditorSceneStore() {
    }

    private static LinkedHashMap<Integer, List<CompoundTag>> storesOf(ServerPlayer player) {
        return STORES.computeIfAbsent(player.getUUID(), key -> new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Integer, List<CompoundTag>> eldest) {
                return size() > MAX_STORES;
            }
        });
    }

    public static void put(ServerPlayer player, int storeId, List<CompoundTag> tags) {
        storesOf(player).put(storeId, new ArrayList<>(tags));
    }

    public static List<CompoundTag> get(ServerPlayer player, int storeId) {
        return storesOf(player).get(storeId);
    }

    public static void putAt(ServerPlayer player, int storeId, int index, CompoundTag tag) {
        if (index < 0 || index >= MAX_ENTITIES) {
            return;
        }
        LinkedHashMap<Integer, List<CompoundTag>> stores = storesOf(player);
        List<CompoundTag> list = index == 0 ? new ArrayList<>() : stores.computeIfAbsent(storeId, key -> new ArrayList<>());
        while (list.size() <= index) {
            list.add(new CompoundTag());
        }
        list.set(index, tag);
        stores.put(storeId, list);
    }

    public static CompoundTag snapshot(Entity entity) {
        CompoundTag tag = new CompoundTag();
        return entity.saveAsPassenger(tag) ? tag : null;
    }

    public static Vec3 position(CompoundTag tag) {
        ListTag pos = tag.getList("Pos", Tag.TAG_DOUBLE);
        if (pos.size() != 3) {
            return null;
        }
        return new Vec3(pos.getDouble(0), pos.getDouble(1), pos.getDouble(2));
    }

    public static Vec3 basePoint(List<CompoundTag> tags) {
        double sumX = 0;
        double sumZ = 0;
        double minY = Double.POSITIVE_INFINITY;
        int count = 0;
        for (CompoundTag tag : tags) {
            Vec3 pos = position(tag);
            if (pos == null) {
                continue;
            }
            sumX += pos.x;
            sumZ += pos.z;
            minY = Math.min(minY, pos.y);
            count++;
        }
        if (count == 0) {
            return Vec3.ZERO;
        }
        return new Vec3(sumX / count, minY, sumZ / count);
    }

    public static void shift(CompoundTag tag, Vec3 offset) {
        Vec3 pos = position(tag);
        if (pos != null) {
            ListTag moved = new ListTag();
            moved.add(DoubleTag.valueOf(pos.x + offset.x));
            moved.add(DoubleTag.valueOf(pos.y + offset.y));
            moved.add(DoubleTag.valueOf(pos.z + offset.z));
            tag.put("Pos", moved);
        }
        ListTag passengers = tag.getList("Passengers", Tag.TAG_COMPOUND);
        for (int i = 0; i < passengers.size(); i++) {
            shift(passengers.getCompound(i), offset);
        }
    }

    public static void stripUuids(CompoundTag tag) {
        tag.remove("UUID");
        ListTag passengers = tag.getList("Passengers", Tag.TAG_COMPOUND);
        for (int i = 0; i < passengers.size(); i++) {
            stripUuids(passengers.getCompound(i));
        }
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        STORES.remove(event.getEntity().getUUID());
    }
}

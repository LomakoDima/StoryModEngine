package com.dimalab.storymodengine.common.actor;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.scripting.registry.ZoneRegistry;
import com.dimalab.storymodengine.common.scripting.validation.PendingZoneChecks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class ActorIndex extends SavedData {

    private static final String DATA_NAME = "storymodengine_actors";
    private static final Set<String> REGISTERED_ZONES = new HashSet<>();

    public record Entry(UUID uuid, ActorKind kind, String dimension, Vec3 position, float yaw, float pitch, CompoundTag props) {

        public ZoneRegistry.Zone zone() {
            return zoneOf(kind, position, props);
        }
    }

    private final Map<String, Entry> entries = new LinkedHashMap<>();

    public static ZoneRegistry.Zone zoneOf(ActorKind kind, Vec3 position, CompoundTag props) {
        if (!kind.hasShape()) {
            return null;
        }
        if ("sphere".equals(props.getString("shape"))) {
            return new ZoneRegistry.Zone(position, props.getDouble("radius"));
        }
        double halfX = props.getDouble("sizeX") / 2.0;
        double halfZ = props.getDouble("sizeZ") / 2.0;
        return ZoneRegistry.Zone.box(new AABB(position.x - halfX, position.y, position.z - halfZ,
                position.x + halfX, position.y + props.getDouble("sizeY"), position.z + halfZ));
    }

    public static ActorIndex get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ActorIndex::load, ActorIndex::new, DATA_NAME);
    }

    public static ActorIndex current() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : get(server);
    }

    public static Entry find(String name, ActorKind kind) {
        ActorIndex index = current();
        if (index == null) {
            return null;
        }
        Entry entry = index.entries.get(name);
        return entry != null && (kind == null || entry.kind == kind) ? entry : null;
    }

    public Map<String, Entry> entries() {
        return entries;
    }

    public boolean nameTaken(String name, UUID except) {
        Entry entry = entries.get(name);
        return entry != null && !entry.uuid.equals(except);
    }

    public String uniqueName(String base, UUID owner) {
        String candidate = base;
        int index = 1;
        while (nameTaken(candidate, owner)) {
            candidate = base + "_" + index;
            index++;
        }
        return candidate;
    }

    public void put(String name, Entry entry) {
        String previous = nameOf(entry.uuid);
        if (previous != null && !previous.equals(name)) {
            entries.remove(previous);
            unregisterZone(previous);
        }
        entries.put(name, entry);
        registerZone(name, entry);
        setDirty();
    }

    public void remove(UUID uuid) {
        String name = nameOf(uuid);
        if (name != null) {
            entries.remove(name);
            unregisterZone(name);
            setDirty();
        }
    }

    public String nameOf(UUID uuid) {
        for (Map.Entry<String, Entry> entry : entries.entrySet()) {
            if (entry.getValue().uuid.equals(uuid)) {
                return entry.getKey();
            }
        }
        return null;
    }

    private static void registerZone(String name, Entry entry) {
        ZoneRegistry.Zone zone = entry.zone();
        if (zone != null) {
            ZoneRegistry.register(name, zone);
            REGISTERED_ZONES.add(name);
        } else {
            unregisterZone(name);
        }
    }

    private static void unregisterZone(String name) {
        if (REGISTERED_ZONES.remove(name)) {
            ZoneRegistry.unregister(name);
        }
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        ActorIndex index = get(event.getServer());
        for (Map.Entry<String, Entry> entry : index.entries.entrySet()) {
            registerZone(entry.getKey(), entry.getValue());
        }
        ZoneRegistry.worldZonesReady(true);
        PendingZoneChecks.flush();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ZoneRegistry.worldZonesReady(false);
        PendingZoneChecks.clear();
        for (String name : REGISTERED_ZONES) {
            ZoneRegistry.unregister(name);
        }
        REGISTERED_ZONES.clear();
    }

    private static ActorIndex load(CompoundTag tag) {
        ActorIndex index = new ActorIndex();
        ListTag list = tag.getList("Actors", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag item = list.getCompound(i);
            ActorKind kind = ActorKind.byId(item.getString("Kind"));
            if (kind == null || !item.hasUUID("Uuid")) {
                continue;
            }
            index.entries.put(item.getString("Name"), new Entry(
                    item.getUUID("Uuid"), kind, item.getString("Dimension"),
                    new Vec3(item.getDouble("X"), item.getDouble("Y"), item.getDouble("Z")),
                    item.getFloat("Yaw"), item.getFloat("Pitch"), kind.sanitize(item.getCompound("Props"))));
        }
        return index;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Map.Entry<String, Entry> entry : entries.entrySet()) {
            Entry value = entry.getValue();
            CompoundTag item = new CompoundTag();
            item.putString("Name", entry.getKey());
            item.putUUID("Uuid", value.uuid);
            item.putString("Kind", value.kind.id());
            item.putString("Dimension", value.dimension);
            item.putDouble("X", value.position.x);
            item.putDouble("Y", value.position.y);
            item.putDouble("Z", value.position.z);
            item.putFloat("Yaw", value.yaw);
            item.putFloat("Pitch", value.pitch);
            item.put("Props", value.props.copy());
            list.add(item);
        }
        tag.put("Actors", list);
        return tag;
    }
}

package com.dimalab.storymodengine.client.entity;

import com.dimalab.storymodengine.common.entity.npc.network.NpcTemplateSnapshot;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ClientNpcTemplates {

    private static volatile Map<String, NpcTemplateSnapshot> templates = Map.of();

    private ClientNpcTemplates() {
    }

    public static void replaceAll(List<NpcTemplateSnapshot> snapshots) {
        Map<String, NpcTemplateSnapshot> map = new LinkedHashMap<>();
        for (NpcTemplateSnapshot snapshot : snapshots) {
            map.put(snapshot.name(), snapshot);
        }
        templates = Collections.unmodifiableMap(map);
    }

    @Nullable
    public static NpcTemplateSnapshot get(String name) {
        return templates.get(name);
    }

    public static Collection<NpcTemplateSnapshot> all() {
        return templates.values();
    }
}

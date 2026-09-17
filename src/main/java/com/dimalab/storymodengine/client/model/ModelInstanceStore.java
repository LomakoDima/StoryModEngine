package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.common.model.ModelDefinition;

import java.util.Map;
import java.util.WeakHashMap;

public final class ModelInstanceStore {

    private final Map<Object, Entry> entries = new WeakHashMap<>();

    public ModelInstance instanceFor(Object owner, ModelDefinition definition) {
        if (definition == null) {
            discard(entries.remove(owner));
            return null;
        }
        Entry entry = entries.get(owner);
        if (entry == null || entry.builtFor != definition) {
            discard(entry);
            entry = new Entry(new ModelInstance(definition), definition);
            entries.put(owner, entry);
        }
        return entry.instance;
    }

    private static void discard(Entry entry) {
        if (entry != null) {
            entry.instance.destroyGpuResources();
        }
    }

    public float deltaSeconds(Object owner, float ageInTicks) {
        Entry entry = entries.get(owner);
        if (entry == null) {
            return 0f;
        }
        float previous = entry.lastAgeInTicks;
        boolean hadPrevious = entry.hasLastAge;
        entry.lastAgeInTicks = ageInTicks;
        entry.hasLastAge = true;
        if (!hadPrevious) {
            return 0f;
        }
        float deltaTicks = Math.max(0f, ageInTicks - previous);
        return Math.min(deltaTicks / TICKS_PER_SECOND, MAX_STEP_SECONDS);
    }

    private static final float TICKS_PER_SECOND = 20f;
    private static final float MAX_STEP_SECONDS = 0.25f;

    private static final class Entry {
        private final ModelInstance instance;
        private final ModelDefinition builtFor;
        private float lastAgeInTicks;
        private boolean hasLastAge;

        private Entry(ModelInstance instance, ModelDefinition builtFor) {
            this.instance = instance;
            this.builtFor = builtFor;
        }
    }
}

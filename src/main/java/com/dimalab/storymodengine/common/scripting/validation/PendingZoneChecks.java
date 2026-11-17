package com.dimalab.storymodengine.common.scripting.validation;

import com.dimalab.storymodengine.common.scripting.diagnostics.DiagnosticReporter;
import com.dimalab.storymodengine.common.scripting.diagnostics.SmeDiagnostic;
import com.dimalab.storymodengine.common.scripting.registry.ZoneRegistry;

import java.util.ArrayList;
import java.util.List;

public final class PendingZoneChecks {

    private static final List<Pending> PENDING = new ArrayList<>();

    private PendingZoneChecks() {
    }

    static synchronized void add(String file, String zone, SmeDiagnostic diagnostic) {
        PENDING.add(new Pending(file, zone, diagnostic));
    }

    public static synchronized int size() {
        return PENDING.size();
    }

    public static synchronized void clear() {
        PENDING.clear();
    }

    public static synchronized int flush() {
        int missing = 0;
        for (Pending pending : PENDING) {
            if (ZoneRegistry.get(pending.zone()) == null) {
                DiagnosticReporter.report(pending.file(), List.of(pending.diagnostic()));
                missing++;
            }
        }
        PENDING.clear();
        return missing;
    }

    private record Pending(String file, String zone, SmeDiagnostic diagnostic) {
    }
}

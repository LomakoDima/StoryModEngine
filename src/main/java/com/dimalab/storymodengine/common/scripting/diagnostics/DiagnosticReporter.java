package com.dimalab.storymodengine.common.scripting.diagnostics;

import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.List;

public final class DiagnosticReporter {

    private DiagnosticReporter() {
    }

    public static int report(String file, List<SmeDiagnostic> diagnostics) {
        int errors = 0;
        for (SmeDiagnostic diagnostic : diagnostics) {
            if (diagnostic.severity() == Severity.ERROR) {
                EngineLog.channel("SME").error(diagnostic.format());
                errors++;
            } else {
                EngineLog.channel("SME").warn(diagnostic.format());
            }
        }
        return errors;
    }
}

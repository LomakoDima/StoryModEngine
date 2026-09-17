package com.dimalab.storymodengine.common.scripting.diagnostics;

import java.util.List;

public class SmeException extends RuntimeException {

    private final List<SmeDiagnostic> diagnostics;

    public SmeException(List<SmeDiagnostic> diagnostics) {
        super(diagnostics.size() + " diagnostic(s) — see getDiagnostics()");
        this.diagnostics = List.copyOf(diagnostics);
    }

    public SmeException(SmeDiagnostic single) {
        this(List.of(single));
    }

    public List<SmeDiagnostic> diagnostics() {
        return diagnostics;
    }
}

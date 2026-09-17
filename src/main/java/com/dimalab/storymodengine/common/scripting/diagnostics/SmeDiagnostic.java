package com.dimalab.storymodengine.common.scripting.diagnostics;

import com.dimalab.storymodengine.common.scripting.ast.SourcePos;

public record SmeDiagnostic(Severity severity, SourcePos pos, String code, String message) {

    public String format() {
        return pos + ": " + severity + " [" + code + "] " + message;
    }
}

package com.dimalab.storymodengine.common.scripting.lexer;

import com.dimalab.storymodengine.common.scripting.diagnostics.SmeException;

public final class LexException extends SmeException {

    public LexException(com.dimalab.storymodengine.common.scripting.diagnostics.SmeDiagnostic diagnostic) {
        super(diagnostic);
    }
}

package com.dimalab.storymodengine.common.scripting.parser;

import com.dimalab.storymodengine.common.scripting.diagnostics.SmeDiagnostic;
import com.dimalab.storymodengine.common.scripting.diagnostics.SmeException;

public final class ParseException extends SmeException {

    public ParseException(SmeDiagnostic diagnostic) {
        super(diagnostic);
    }
}

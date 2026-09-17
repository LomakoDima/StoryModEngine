package com.dimalab.storymodengine.common.scripting.ast;

public record SourcePos(String file, int line, int column) {

    public static final SourcePos UNKNOWN = new SourcePos("<unknown>", 0, 0);

    @Override
    public String toString() {
        return file + ":" + line + ":" + column;
    }
}

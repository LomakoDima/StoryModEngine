package com.dimalab.storymodengine.common.scripting.ast;

public record IncludeNode(SourcePos pos, String relativeFilePath) implements SmeNode {
}

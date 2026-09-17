package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record MetadataTag(SourcePos pos, String name, List<Object> args) implements SmeNode {
}

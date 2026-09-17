package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record ContainerDeclNode(SourcePos pos, String name, List<MetadataTag> tags, String title, int rows,
                                boolean perPlayer) implements SmeNode {
}

package com.dimalab.storymodengine.common.scripting.ast;

import java.util.List;

public record NpcDeclNode(SourcePos pos, String name, List<MetadataTag> tags, String model, String skin,
                           String behavior, String displayName, List<NpcAttributeSpec> attributes,
                           double x, double y, double z, List<StmtNode> onInteract,
                           List<StmtNode> onShiftInteract, int inventorySize,
                           List<NpcHandlerNode> handlers) implements SmeNode {

    public List<StmtNode> handler(String event) {
        for (NpcHandlerNode handler : handlers) {
            if (handler.event().equals(event)) {
                return handler.body();
            }
        }
        return List.of();
    }
}

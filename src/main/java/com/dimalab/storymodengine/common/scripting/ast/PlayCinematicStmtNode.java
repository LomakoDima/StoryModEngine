package com.dimalab.storymodengine.common.scripting.ast;

public record PlayCinematicStmtNode(SourcePos pos, String cutsceneId, Placement placement,
                                    float x, float y, float z, float yaw, boolean hasYaw, boolean follow) implements StmtNode {

    public enum Placement {
        RECORDED,
        HERE,
        AT
    }

    public PlayCinematicStmtNode(SourcePos pos, String cutsceneId) {
        this(pos, cutsceneId, Placement.RECORDED, 0f, 0f, 0f, 0f, false, false);
    }
}

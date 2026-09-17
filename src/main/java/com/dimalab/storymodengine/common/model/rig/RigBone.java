package com.dimalab.storymodengine.common.model.rig;

import java.util.List;

public record RigBone(String name, String parent, String anchor, List<String> members) {

    public static RigBone of(String name, String parent, String anchor, String... members) {
        return new RigBone(name, parent, anchor, List.of(members));
    }
}

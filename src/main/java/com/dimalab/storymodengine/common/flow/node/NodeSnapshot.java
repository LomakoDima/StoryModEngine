package com.dimalab.storymodengine.common.flow.node;

import java.util.ArrayList;
import java.util.List;

public final class NodeSnapshot {

    public List<Integer> path = new ArrayList<>();
    public NodeState state = NodeState.NOT_STARTED;

    public NodeSnapshot() {
    }

    public NodeSnapshot(List<Integer> path, NodeState state) {
        this.path = path;
        this.state = state;
    }
}

package com.dimalab.storymodengine.common.flow.node;

import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.ArrayList;
import java.util.List;

public final class SubFlow extends Node {

    private final Flow inner;
    private Node innerRoot;

    public SubFlow(Flow inner) {
        this.inner = inner;
    }

    @Override
    protected void onStart(FlowContext context) {
        innerRoot = inner.instantiate();
        innerRoot.start(context);
        EngineLog.channel("Flow").trace("SubFlow: started");
    }

    @Override
    protected void onTick(FlowContext context) {
        innerRoot.tick(context);
        if (innerRoot.state() == NodeState.COMPLETED) {
            complete();
        } else if (innerRoot.state() == NodeState.FAILED) {
            failFrom(innerRoot);
        }
    }

    @Override
    protected void onCancel(FlowContext context) {
        if (innerRoot != null) {
            innerRoot.cancel(context);
        }
    }

    @Override
    public Node activeLeaf() {
        return innerRoot != null ? innerRoot.activeLeaf() : this;
    }

    @Override
    public void collect(List<Integer> path, List<NodeSnapshot> out) {
        if (state() == NodeState.NOT_STARTED) {
            return;
        }
        out.add(new NodeSnapshot(new ArrayList<>(path), state()));
        if (state() == NodeState.RUNNING && innerRoot != null) {
            List<Integer> childPath = new ArrayList<>(path);
            childPath.add(0);
            innerRoot.collect(childPath, out);
        }
    }

    @Override
    public void restore(List<Integer> path, List<NodeSnapshot> all, FlowContext context) {
        NodeSnapshot mine = findEntry(path, all);
        if (mine == null) {
            return;
        }
        if (mine.state != NodeState.RUNNING) {
            forceState(mine.state);
            return;
        }
        markRunning();
        innerRoot = inner.instantiate();
        List<Integer> childPath = new ArrayList<>(path);
        childPath.add(0);
        innerRoot.restore(childPath, all, context);
        EngineLog.channel("Flow").debug("SubFlow: restored");
    }
}

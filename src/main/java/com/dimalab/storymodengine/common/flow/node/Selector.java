package com.dimalab.storymodengine.common.flow.node;

import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.ArrayList;
import java.util.List;

public final class Selector extends Node {

    private final List<Flow> children;
    private int index;
    private Node current;

    public Selector(List<Flow> children) {
        this.children = children;
    }

    @Override
    protected void onStart(FlowContext context) {
        if (children.isEmpty()) {
            fail("no alternatives to try");
            return;
        }
        startChild(context);
    }

    @Override
    protected void onTick(FlowContext context) {
        current.tick(context);
        switch (current.state()) {
            case COMPLETED -> {
                EngineLog.channel("Flow").trace("Selector: node {} succeeded, stopping", index);
                complete();
            }
            case FAILED -> {
                EngineLog.channel("Flow").trace("Selector: node {} failed, trying next", index);
                index++;
                if (index >= children.size()) {
                    EngineLog.channel("Flow").debug("Selector: all {} node(s) failed", children.size());
                    failFrom(current, "all " + children.size() + " alternatives failed, last: ");
                } else {
                    startChild(context);
                }
            }
            default -> {
            }
        }
    }

    private void startChild(FlowContext context) {
        current = children.get(index).instantiate();
        current.start(context);
        EngineLog.channel("Flow").trace("Selector: node {} started", index);
    }

    @Override
    protected void onCancel(FlowContext context) {
        if (current != null) {
            current.cancel(context);
        }
    }

    @Override
    public Node activeLeaf() {
        return state() == NodeState.RUNNING && current != null ? current.activeLeaf() : this;
    }

    @Override
    public void collect(List<Integer> path, List<NodeSnapshot> out) {
        if (state() == NodeState.NOT_STARTED) {
            return;
        }
        out.add(new NodeSnapshot(new ArrayList<>(path), state()));
        if (state() == NodeState.RUNNING && current != null) {
            List<Integer> childPath = new ArrayList<>(path);
            childPath.add(index);
            current.collect(childPath, out);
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
        Integer childIndex = findChildIndex(path, all);
        if (childIndex == null) {
            start(context);
            return;
        }
        index = childIndex;
        markRunning();
        current = children.get(index).instantiate();
        List<Integer> childPath = new ArrayList<>(path);
        childPath.add(index);
        current.restore(childPath, all, context);
        EngineLog.channel("Flow").debug("Selector: restored to node {}", index);
    }
}

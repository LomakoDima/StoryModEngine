package com.dimalab.storymodengine.common.flow.node;

import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.ArrayList;
import java.util.List;

public final class Parallel extends Node {

    private final List<Flow> childFlows;
    private List<Node> children;

    public Parallel(List<Flow> childFlows) {
        this.childFlows = childFlows;
    }

    @Override
    protected void onStart(FlowContext context) {
        if (childFlows.isEmpty()) {
            complete();
            return;
        }
        children = childFlows.stream().map(Flow::instantiate).toList();
        children.forEach(child -> child.start(context));
        EngineLog.channel("Flow").trace("Parallel: started {} node(s)", children.size());
    }

    @Override
    protected void onTick(FlowContext context) {
        for (Node child : children) {
            child.tick(context);
        }
        if (children.stream().anyMatch(child -> child.state() == NodeState.FAILED)) {
            EngineLog.channel("Flow").debug("Parallel: at least one node failed, cancelling the rest");
            Node failed = children.stream().filter(child -> child.state() == NodeState.FAILED).findFirst().orElse(null);
            for (Node child : children) {
                child.cancel(context);
            }
            failFrom(failed, "parallel branch failed: ");
            return;
        }
        if (children.stream().allMatch(child -> child.state() == NodeState.COMPLETED)) {
            complete();
        }
    }

    @Override
    protected void onCancel(FlowContext context) {
        if (children != null) {
            children.forEach(child -> child.cancel(context));
        }
    }

    @Override
    public void collect(List<Integer> path, List<NodeSnapshot> out) {
        if (state() == NodeState.NOT_STARTED) {
            return;
        }
        out.add(new NodeSnapshot(new ArrayList<>(path), state()));
        if (state() == NodeState.RUNNING && children != null) {
            for (int i = 0; i < children.size(); i++) {
                List<Integer> childPath = new ArrayList<>(path);
                childPath.add(i);
                children.get(i).collect(childPath, out);
            }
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
        children = childFlows.stream().map(Flow::instantiate).toList();
        List<Integer> restoredIndices = findChildIndices(path, all);
        for (int i = 0; i < children.size(); i++) {
            List<Integer> childPath = new ArrayList<>(path);
            childPath.add(i);
            if (restoredIndices.contains(i)) {
                children.get(i).restore(childPath, all, context);
            } else {
                children.get(i).start(context);
            }
        }
        EngineLog.channel("Flow").debug("Parallel: restored {} node(s)", children.size());
    }
}

package com.dimalab.storymodengine.common.flow.node;

import com.dimalab.storymodengine.common.flow.FlowContext;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

public abstract class Node {

    private NodeState state = NodeState.NOT_STARTED;
    private String label;
    private String failureReason;
    private String failureWhere;

    public final NodeState state() {
        return state;
    }

    public final void start(FlowContext context) {
        if (state != NodeState.NOT_STARTED) {
            return;
        }
        state = NodeState.RUNNING;
        onStart(context);
    }

    public final void tick(FlowContext context) {
        if (state != NodeState.RUNNING) {
            return;
        }
        onTick(context);
    }

    public final void cancel(FlowContext context) {
        if (state != NodeState.RUNNING) {
            return;
        }
        onCancel(context);
        state = NodeState.CANCELLED;
    }

    public Node activeLeaf() {
        return this;
    }

    public void collect(List<Integer> path, List<NodeSnapshot> out) {
        if (state != NodeState.NOT_STARTED) {
            out.add(new NodeSnapshot(new ArrayList<>(path), state));
        }
    }

    public void restore(List<Integer> path, List<NodeSnapshot> all, FlowContext context) {
        NodeSnapshot mine = findEntry(path, all);
        if (mine == null) {
            return;
        }
        if (mine.state == NodeState.RUNNING) {
            start(context);
        } else {
            forceState(mine.state);
        }
    }

    protected void onStart(FlowContext context) {
    }

    protected void onTick(FlowContext context) {
    }

    protected void onCancel(FlowContext context) {
    }

    protected final void complete() {
        state = NodeState.COMPLETED;
    }

    protected final void fail() {
        fail("failed");
    }

    protected final void fail(String reason) {
        failureReason = reason;
        failureWhere = label;
        state = NodeState.FAILED;
    }

    protected final void failFrom(Node child) {
        failFrom(child, null);
    }

    protected final void failFrom(Node child, String prefix) {
        String childReason = child == null || child.failureReason == null ? "failed" : child.failureReason;
        failureReason = prefix == null ? childReason : prefix + childReason;
        failureWhere = child != null && child.failureWhere != null ? child.failureWhere : label;
        state = NodeState.FAILED;
    }

    public final String failureReason() {
        return failureReason;
    }

    public final String failureWhere() {
        return failureWhere;
    }

    public final String describeFailure() {
        String reason = failureReason == null ? "failed" : failureReason;
        return failureWhere == null ? reason : failureWhere + ": " + reason;
    }

    public final Node withLabel(String value) {
        label = value;
        return this;
    }

    public final String label() {
        return label;
    }

    protected final void markRunning() {
        state = NodeState.RUNNING;
    }

    protected final void forceState(NodeState newState) {
        state = newState;
    }

    protected static NodeSnapshot findEntry(List<Integer> path, List<NodeSnapshot> all) {
        for (NodeSnapshot snapshot : all) {
            if (snapshot.path.equals(path)) {
                return snapshot;
            }
        }
        return null;
    }

    protected static Integer findChildIndex(List<Integer> parentPath, List<NodeSnapshot> all) {
        for (NodeSnapshot snapshot : all) {
            if (snapshot.path.size() == parentPath.size() + 1 && startsWith(snapshot.path, parentPath)) {
                return snapshot.path.get(parentPath.size());
            }
        }
        return null;
    }

    protected static List<Integer> findChildIndices(List<Integer> parentPath, List<NodeSnapshot> all) {
        var indices = new TreeSet<Integer>();
        for (NodeSnapshot snapshot : all) {
            if (snapshot.path.size() >= parentPath.size() + 1 && startsWith(snapshot.path, parentPath)) {
                indices.add(snapshot.path.get(parentPath.size()));
            }
        }
        return new ArrayList<>(indices);
    }

    private static boolean startsWith(List<Integer> path, List<Integer> prefix) {
        if (path.size() < prefix.size()) {
            return false;
        }
        for (int i = 0; i < prefix.size(); i++) {
            if (!path.get(i).equals(prefix.get(i))) {
                return false;
            }
        }
        return true;
    }
}

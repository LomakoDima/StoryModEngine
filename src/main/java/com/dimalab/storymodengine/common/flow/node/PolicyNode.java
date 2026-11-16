package com.dimalab.storymodengine.common.flow.node;

import com.dimalab.storymodengine.common.flow.FailurePolicy;
import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.ArrayList;
import java.util.List;

public final class PolicyNode extends Node {

    private final FailurePolicy policy;
    private final Flow primary;
    private final Flow fallback;
    private final int maxAttempts;

    private int attempt;
    private boolean runningFallback;
    private Node current;

    public PolicyNode(FailurePolicy policy, Flow primary, Flow fallback, int maxAttempts) {
        this.policy = policy;
        this.primary = primary;
        this.fallback = fallback;
        this.maxAttempts = maxAttempts;
    }

    @Override
    protected void onStart(FlowContext context) {
        attempt = 1;
        startChild(primary, context);
    }

    @Override
    protected void onTick(FlowContext context) {
        current.tick(context);
        switch (current.state()) {
            case COMPLETED -> complete();
            case FAILED -> handleFailure(context);
            default -> {
            }
        }
    }

    private void handleFailure(FlowContext context) {
        switch (policy) {
            case FAIL -> failFrom(current);
            case IGNORE -> {
                EngineLog.channel("Flow").debug("PolicyNode: IGNORE — treating failure as success");
                complete();
            }
            case RETRY -> {
                if (attempt < maxAttempts) {
                    attempt++;
                    EngineLog.channel("Flow").debug("PolicyNode: RETRY attempt {}/{}", attempt, maxAttempts);
                    startChild(primary, context);
                } else {
                    EngineLog.channel("Flow").debug("PolicyNode: RETRY exhausted after {} attempt(s)", maxAttempts);
                    failFrom(current, "gave up after " + maxAttempts + " attempt(s): ");
                }
            }
            case FALLBACK -> {
                if (!runningFallback && fallback != null) {
                    runningFallback = true;
                    EngineLog.channel("Flow").debug("PolicyNode: FALLBACK — running alternative");
                    startChild(fallback, context);
                } else {
                    failFrom(current, runningFallback ? "fallback failed: " : "");
                }
            }
        }
    }

    private void startChild(Flow flow, FlowContext context) {
        current = flow.instantiate();
        current.start(context);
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
            int index = runningFallback ? -1 : (attempt - 1);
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
        markRunning();
        if (childIndex < 0) {
            runningFallback = true;
            attempt = 1;
            current = fallback.instantiate();
        } else {
            runningFallback = false;
            attempt = childIndex + 1;
            current = primary.instantiate();
        }
        List<Integer> childPath = new ArrayList<>(path);
        childPath.add(childIndex);
        current.restore(childPath, all, context);
        EngineLog.channel("Flow").debug("PolicyNode: restored (fallback={}, attempt={})", runningFallback, attempt);
    }
}

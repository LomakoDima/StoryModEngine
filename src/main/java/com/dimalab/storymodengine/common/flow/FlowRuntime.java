package com.dimalab.storymodengine.common.flow;

import com.dimalab.storymodengine.api.flow.FlowRunState;
import com.dimalab.storymodengine.common.flow.node.Choice;
import com.dimalab.storymodengine.common.flow.node.Node;
import com.dimalab.storymodengine.common.flow.node.NodeSnapshot;
import com.dimalab.storymodengine.common.flow.node.NodeState;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

public final class FlowRuntime {

    private final ResourceLocation flowId;
    private final FlowContext context;
    private final Node root;

    private FlowRuntime(ResourceLocation flowId, FlowContext context, Node root) {
        this.flowId = flowId;
        this.context = context;
        this.root = root;
    }

    public static FlowRuntime start(ResourceLocation flowId, Flow flow, FlowContext context) {
        Node root = flow.instantiate();
        FlowRuntime runtime = new FlowRuntime(flowId, context, root);
        root.start(context);
        EngineLog.channel("Flow").info("Flow {} started for {}", flowId, playerName(context));
        return runtime;
    }

    public static FlowRuntime resume(ResourceLocation flowId, Flow flow, FlowContext context, FlowState state) {
        Node root = flow.instantiate();
        FlowRuntime runtime = new FlowRuntime(flowId, context, root);
        root.restore(List.of(), state.snapshots, context);
        EngineLog.channel("Flow").info("Flow {} restored for {} (was {})", flowId, playerName(context), state.rootState);
        return runtime;
    }

    private static String playerName(FlowContext context) {
        return context.player() == null ? "<no player>" : context.player().getGameProfile().getName();
    }

    public ResourceLocation flowId() {
        return flowId;
    }

    public ServerPlayer player() {
        return context.player();
    }

    public NodeState state() {
        return root.state();
    }

    public String failureDescription() {
        return root.describeFailure();
    }

    public void tick() {
        root.tick(context);
    }

    public void cancel() {
        root.cancel(context);
    }

    public boolean selectChoice(String transitionId) {
        Node active = root.activeLeaf();
        if (!(active instanceof Choice choice)) {
            EngineLog.channel("Flow").warn(
                    "Flow {}: selectChoice({}) ignored — not currently awaiting a choice", flowId, transitionId);
            return false;
        }
        return choice.select(transitionId, context);
    }

    public FlowState toFlowState() {
        List<NodeSnapshot> snapshots = new ArrayList<>();
        root.collect(List.of(), snapshots);
        return new FlowState(flowId, FlowRunState.NOT_STARTED, root.state(), snapshots);
    }
}

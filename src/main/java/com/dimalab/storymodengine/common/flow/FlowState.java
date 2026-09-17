package com.dimalab.storymodengine.common.flow;

import com.dimalab.storymodengine.api.flow.FlowRunState;
import com.dimalab.storymodengine.common.flow.node.NodeSnapshot;
import com.dimalab.storymodengine.common.flow.node.NodeState;
import com.dimalab.storymodengine.common.network.serialization.Serializer;
import com.dimalab.storymodengine.common.network.serialization.SerializerRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public final class FlowState {

    public static final int CURRENT_VERSION = 1;

    public ResourceLocation flowId;
    public FlowRunState runState = FlowRunState.NOT_STARTED;
    public NodeState rootState = NodeState.NOT_STARTED;
    public List<NodeSnapshot> snapshots = new ArrayList<>();

    public FlowState() {
    }

    public FlowState(ResourceLocation flowId, FlowRunState runState, NodeState rootState, List<NodeSnapshot> snapshots) {
        this.flowId = flowId;
        this.runState = runState;
        this.rootState = rootState;
        this.snapshots = snapshots;
    }

    public static void registerSerializer() {
        Serializer<Object> flowIdSerializer = SerializerRegistry.resolve(ResourceLocation.class);
        Serializer<Object> runStateSerializer = SerializerRegistry.resolve(FlowRunState.class);
        Serializer<Object> rootStateSerializer = SerializerRegistry.resolve(NodeState.class);
        Serializer<Object> snapshotSerializer = SerializerRegistry.resolve(NodeSnapshot.class);

        SerializerRegistry.register(FlowState.class, Serializer.of(
                (FlowState value, FriendlyByteBuf buf) -> {
                    buf.writeVarInt(CURRENT_VERSION);
                    flowIdSerializer.write(value.flowId, buf);
                    runStateSerializer.write(value.runState, buf);
                    rootStateSerializer.write(value.rootState, buf);
                    buf.writeVarInt(value.snapshots.size());
                    for (NodeSnapshot snapshot : value.snapshots) {
                        snapshotSerializer.write(snapshot, buf);
                    }
                },
                buf -> {
                    int version = buf.readVarInt();
                    if (version != CURRENT_VERSION) {
                        throw new IllegalStateException("FlowState format version mismatch: found "
                                + version + ", engine expects " + CURRENT_VERSION + " — discarding");
                    }
                    FlowState state = new FlowState();
                    state.flowId = (ResourceLocation) flowIdSerializer.read(buf);
                    state.runState = (FlowRunState) runStateSerializer.read(buf);
                    state.rootState = (NodeState) rootStateSerializer.read(buf);
                    int size = buf.readVarInt();
                    if (size < 0 || size > SerializerRegistry.MAX_COLLECTION_SIZE) {
                        throw new IllegalArgumentException("Refusing to decode " + size
                                + " FlowState snapshot(s) (max " + SerializerRegistry.MAX_COLLECTION_SIZE + ")");
                    }
                    List<NodeSnapshot> snapshots = new ArrayList<>(size);
                    for (int i = 0; i < size; i++) {
                        snapshots.add((NodeSnapshot) snapshotSerializer.read(buf));
                    }
                    state.snapshots = snapshots;
                    return state;
                }));
    }
}

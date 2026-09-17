package com.dimalab.storymodengine.common.flow;

import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

public final class FlowContext {

    private final ServerPlayer player;
    private final Blackboard blackboard;

    public FlowContext(ServerPlayer player, ResourceLocation flowId) {
        this.player = player;
        this.blackboard = new Blackboard(flowId);
    }

    public ServerPlayer player() {
        return player;
    }

    public Level level() {
        return player.level();
    }

    public void log(String message, Object... args) {
        EngineLog.channel("Flow").debug(message, args);
    }

    public <T> T getVariable(Scope scope, String key) {
        return blackboard.get(scope, key);
    }

    public <T> void setVariable(Scope scope, String key, T value) {
        blackboard.set(scope, key, value);
    }

    public void put(String key, Object value) {
        setVariable(Scope.INSTANCE, key, value);
    }

    public <T> T get(String key) {
        return getVariable(Scope.INSTANCE, key);
    }
}

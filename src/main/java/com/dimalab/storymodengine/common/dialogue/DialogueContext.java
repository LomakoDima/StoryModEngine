package com.dimalab.storymodengine.common.dialogue;

import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.flow.Scope;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;

public final class DialogueContext {

    private final FlowContext flowContext;
    private final ResourceLocation dialogueId;
    private final Map<String, Integer> actorEntityIds = new HashMap<>();

    DialogueContext(FlowContext flowContext, ResourceLocation dialogueId) {
        this.flowContext = flowContext;
        this.dialogueId = dialogueId;
    }

    public ServerPlayer player() {
        return flowContext.player();
    }

    public Level level() {
        return flowContext.level();
    }

    public FlowContext flowContext() {
        return flowContext;
    }

    public ResourceLocation dialogueId() {
        return dialogueId;
    }

    public void bind(String name, int entityId) {
        actorEntityIds.put(name, entityId);
    }

    public Entity resolveActor(String name) {
        Integer entityId = actorEntityIds.get(name);
        if (entityId == null || level() == null) {
            return null;
        }
        return level().getEntity(entityId);
    }

    public <T> T getVariable(Scope scope, String key) {
        return flowContext.getVariable(scope, key);
    }

    public <T> void setVariable(Scope scope, String key, T value) {
        flowContext.setVariable(scope, key, value);
    }

    public void close() {
        DialogueSystem.stop(player());
    }
}

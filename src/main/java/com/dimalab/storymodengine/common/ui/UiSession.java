package com.dimalab.storymodengine.common.ui;

import com.dimalab.storymodengine.common.network.Network;
import com.dimalab.storymodengine.common.ui.network.PatchUiDataPacket;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.function.Consumer;

public final class UiSession {

    private final int id;
    private final ServerPlayer player;
    private final String screenId;
    private final CompoundTag state = new CompoundTag();
    private Consumer<CompoundTag> eventHandler;
    private Runnable closeHandler;
    private boolean open = true;

    private boolean unsent = true;

    UiSession(int id, ServerPlayer player, String screenId) {
        this.id = id;
        this.player = player;
        this.screenId = screenId;
    }

    public int id() {
        return id;
    }

    public ServerPlayer player() {
        return player;
    }

    public String screenId() {
        return screenId;
    }

    public boolean isOpen() {
        return open;
    }

    public void put(String key, Tag value) {
        state.put(key, value);
        if (!open) {
            return;
        }
        if (unsent) {
            return;
        }
        CompoundTag patch = new CompoundTag();
        patch.put(key, value);
        Network.sendToPlayer(player, new PatchUiDataPacket(id, patch, List.of()));
    }

    public void putString(String key, String value) {
        put(key, StringTag.valueOf(value));
    }

    public void putInt(String key, int value) {
        put(key, IntTag.valueOf(value));
    }

    public void putFloat(String key, float value) {
        put(key, FloatTag.valueOf(value));
    }

    public void putBoolean(String key, boolean value) {
        put(key, ByteTag.valueOf(value));
    }

    public void remove(String key) {
        state.remove(key);
        if (!open || unsent) {
            return;
        }
        Network.sendToPlayer(player, new PatchUiDataPacket(id, new CompoundTag(), List.of(key)));
    }

    public void edit(Consumer<UiSessionBatch> block) {
        UiSessionBatch batch = new UiSessionBatch();
        block.accept(batch);
        if (batch.isEmpty()) {
            return;
        }
        for (String key : batch.patch().getAllKeys()) {
            state.put(key, batch.patch().get(key));
        }
        for (String key : batch.removed()) {
            state.remove(key);
        }
        if (open && !unsent) {
            Network.sendToPlayer(player, new PatchUiDataPacket(id, batch.patch(), List.copyOf(batch.removed())));
        }
    }

    public void onEvent(Consumer<CompoundTag> handler) {
        this.eventHandler = handler;
    }

    public void onClose(Runnable handler) {
        this.closeHandler = handler;
    }

    public void close() {
        UiSessionManager.close(this);
    }

    CompoundTag initialState() {
        unsent = false;
        return state.copy();
    }

    void markClosed() {
        open = false;
    }

    void dispatchEvent(CompoundTag payload) {
        if (eventHandler != null) {
            eventHandler.accept(payload);
        }
    }

    void dispatchClose() {
        if (closeHandler != null) {
            closeHandler.run();
        }
    }
}

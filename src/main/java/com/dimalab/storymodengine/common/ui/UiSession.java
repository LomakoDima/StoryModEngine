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

/**
 * One player's one open screen. Mirrors {@code DialogueInstance}'s per-open-thing shape, but keyed
 * by a session id (not the player's UUID alone) since a player may have several UI sessions open at
 * once — nothing in this framework enforces "one screen at a time" the way {@code DialogueSystem}
 * enforces one dialogue at a time.
 *
 * <p>{@code .sme} has no closure syntax, so it never authors {@link #onEvent}/{@link #onClose}
 * directly — a {@link UiSessionHandler}, ordinary hand-written Java registered once at mod init,
 * does that when {@link UiSessionManager#open} calls its {@code onOpen}. {@code .sme}'s only job
 * stays "open the thing by name" ({@code open_ui "screen_id"}), exactly like {@code open_shop}.
 */
public final class UiSession {

    private final int id;
    private final ServerPlayer player;
    private final String screenId;
    private final CompoundTag state = new CompoundTag();
    private Consumer<CompoundTag> eventHandler;
    private Runnable closeHandler;
    private boolean open = true;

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

    /** Whether this session is still open — false once {@link #close()} has run or the client closed it. */
    public boolean isOpen() {
        return open;
    }

    /** Sets one value and immediately patches it to the client, if still open. */
    public void put(String key, Tag value) {
        state.put(key, value);
        if (!open) {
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

    /** Clears one value and notifies the client, if still open. */
    public void remove(String key) {
        state.remove(key);
        if (!open) {
            return;
        }
        Network.sendToPlayer(player, new PatchUiDataPacket(id, new CompoundTag(), List.of(key)));
    }

    /**
     * Batches several changes into one {@link PatchUiDataPacket} instead of one packet per {@link
     * #put}/{@link #remove} call — the same "several small writes, one network round trip" shape
     * {@code Capabilities.markDirty}+{@code sync} already separates elsewhere in this engine.
     */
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
        if (open) {
            Network.sendToPlayer(player, new PatchUiDataPacket(id, batch.patch(), List.copyOf(batch.removed())));
        }
    }

    /** Registered once by this screen's {@link UiSessionHandler} when the session opens. */
    public void onEvent(Consumer<CompoundTag> handler) {
        this.eventHandler = handler;
    }

    /** Registered once by this screen's {@link UiSessionHandler}; runs whether the server or the player closed it. */
    public void onClose(Runnable handler) {
        this.closeHandler = handler;
    }

    public void close() {
        UiSessionManager.close(this);
    }

    /** A defensive copy — what {@code OpenUiScreenPacket} actually sends as this session's initial state. */
    CompoundTag initialState() {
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

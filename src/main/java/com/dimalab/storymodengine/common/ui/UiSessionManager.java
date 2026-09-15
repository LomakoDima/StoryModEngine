package com.dimalab.storymodengine.common.ui;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.network.Network;
import com.dimalab.storymodengine.common.ui.network.CloseUiPacket;
import com.dimalab.storymodengine.common.ui.network.OpenUiScreenPacket;
import com.dimalab.storymodengine.common.ui.network.ShowUiHudPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Server-side session bookkeeping — mirrors {@code dialogue.DialogueSystem}'s {@code ACTIVE} map
 * shape, but keyed by a monotonic session id rather than the player's UUID alone: a player may have
 * several UI sessions open at once (this framework enforces no "one screen at a time" policy the
 * way dialogue does). A session backs either a screen ({@link #open}) or a HUD overlay ({@link #openHud}); data
 * patches, events and closing work the same for both.
 */
public final class UiSessionManager {

    private static final Map<Integer, UiSession> SESSIONS = new ConcurrentHashMap<>();
    private static final AtomicInteger NEXT_ID = new AtomicInteger(1);

    /** {@code "<player uuid>|<hudId>" -> session id}: a player sees each HUD overlay at most once. */
    private static final Map<String, Integer> HUD_SESSIONS = new ConcurrentHashMap<>();

    private UiSessionManager() {
    }

    /** The one entry point {@code UiStoryCommands.openUi} calls — {@code .sme}'s entire surface for this framework. */
    public static UiSession open(ServerPlayer player, String screenId) {
        UiSessionHandler handler = UiSessionHandlerRegistry.get(screenId);
        if (handler == null) {
            EngineLog.channel("Ui").warn("open_ui: no session handler registered for screen '{}'", screenId);
            return null;
        }
        UiSession session = new UiSession(NEXT_ID.getAndIncrement(), player, screenId);
        SESSIONS.put(session.id(), session);
        handler.onOpen(player, session);
        Network.sendToPlayer(player, new OpenUiScreenPacket(session.id(), screenId, session.initialState()));
        return session;
    }

    /**
     * Shows HUD overlay {@code hudId} to {@code player}, replacing it if already shown. A handler registered under the
     * same id seeds its data and reacts to its events, as for a screen; unlike a screen, an overlay may have none — many
     * only display.
     */
    public static UiSession openHud(ServerPlayer player, String hudId) {
        hideHud(player, hudId);
        UiSession session = new UiSession(NEXT_ID.getAndIncrement(), player, hudId);
        SESSIONS.put(session.id(), session);
        HUD_SESSIONS.put(hudKey(player, hudId), session.id());
        UiSessionHandler handler = UiSessionHandlerRegistry.get(hudId);
        if (handler != null) {
            handler.onOpen(player, session);
        }
        Network.sendToPlayer(player, new ShowUiHudPacket(session.id(), hudId, session.initialState()));
        return session;
    }

    /** Hides HUD overlay {@code hudId} from {@code player} and closes its session; nothing happens if it isn't shown. */
    public static void hideHud(ServerPlayer player, String hudId) {
        Integer sessionId = HUD_SESSIONS.remove(hudKey(player, hudId));
        if (sessionId == null) {
            return;
        }
        UiSession session = SESSIONS.get(sessionId);
        if (session != null) {
            close(session);
        }
    }

    /** Called by {@link UiSession#close()} — server-initiated close, so the client is told to dismiss the screen or overlay. */
    static void close(UiSession session) {
        if (!SESSIONS.remove(session.id(), session)) {
            return;
        }
        HUD_SESSIONS.values().remove(session.id());
        session.markClosed();
        Network.sendToPlayer(session.player(), new CloseUiPacket(session.id()));
        session.dispatchClose();
    }

    /** Called by {@code UiEventPacket.handle} (a different package) — rejects anything not owned by the actual sender. */
    public static void onClientEvent(ServerPlayer sender, int sessionId, CompoundTag payload) {
        UiSession session = SESSIONS.get(sessionId);
        if (session == null || !session.player().getUUID().equals(sender.getUUID())) {
            EngineLog.channel("Ui").warn(
                    "UiEventPacket for unowned/unknown session {} from {}", sessionId, sender.getGameProfile().getName());
            return;
        }
        session.dispatchEvent(payload);
    }

    /** Called by {@code CloseUiPacket.handle} (a different package) on the server — the player closed the screen themselves, so no {@code CloseUiPacket} is sent back. */
    public static void onClientClosed(ServerPlayer sender, int sessionId) {
        UiSession session = SESSIONS.get(sessionId);
        if (session == null || !session.player().getUUID().equals(sender.getUUID())) {
            return;
        }
        if (SESSIONS.remove(sessionId, session)) {
            HUD_SESSIONS.values().remove(sessionId);
            session.markClosed();
            session.dispatchClose();
        }
    }

    private static String hudKey(ServerPlayer player, String hudId) {
        return player.getUUID() + "|" + hudId;
    }
}

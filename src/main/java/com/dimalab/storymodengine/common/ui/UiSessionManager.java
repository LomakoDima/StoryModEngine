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
import java.util.function.Consumer;

public final class UiSessionManager {

    private static final Map<Integer, UiSession> SESSIONS = new ConcurrentHashMap<>();
    private static final AtomicInteger NEXT_ID = new AtomicInteger(1);

    private static final Map<String, Integer> HUD_SESSIONS = new ConcurrentHashMap<>();

    private UiSessionManager() {
    }

    public static UiSession open(ServerPlayer player, String screenId) {
        UiSessionHandler handler = UiSessionHandlerRegistry.get(screenId);
        if (handler == null) {
            EngineLog.channel("Ui").warn("open_ui: no session handler registered for screen '{}'", screenId);
            return null;
        }
        return open(player, screenId, session -> handler.onOpen(player, session));
    }

    public static UiSession open(ServerPlayer player, String screenId, Consumer<UiSession> setup) {
        UiSession session = new UiSession(NEXT_ID.getAndIncrement(), player, screenId);
        SESSIONS.put(session.id(), session);
        setup.accept(session);
        Network.sendToPlayer(player, new OpenUiScreenPacket(session.id(), screenId, session.initialState()));
        return session;
    }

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

    static void close(UiSession session) {
        if (!SESSIONS.remove(session.id(), session)) {
            return;
        }
        HUD_SESSIONS.values().remove(session.id());
        session.markClosed();
        Network.sendToPlayer(session.player(), new CloseUiPacket(session.id()));
        session.dispatchClose();
    }

    public static void onClientEvent(ServerPlayer sender, int sessionId, CompoundTag payload) {
        UiSession session = SESSIONS.get(sessionId);
        if (session == null || !session.player().getUUID().equals(sender.getUUID())) {
            EngineLog.channel("Ui").warn(
                    "UiEventPacket for unowned/unknown session {} from {}", sessionId, sender.getGameProfile().getName());
            return;
        }
        session.dispatchEvent(payload);
    }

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

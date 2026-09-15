package com.dimalab.storymodengine.common.ui.screens;

import com.dimalab.storymodengine.common.ui.UiSession;
import com.dimalab.storymodengine.common.ui.UiSessionHandlerRegistry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Example/reference content for this framework, not part of it — server-side half of the
 * {@code "confirm_dialog"} screen (Kotlin content in {@code client/ui/screens/ConfirmDialogScreen.kt}).
 * Seeds the session's {@code message} and reacts to the client's {@code action} event. Registered
 * once at mod init (see {@code EngineBootstrap}) — {@code .sme} never implements this directly, it
 * only ever calls {@code open_ui "confirm_dialog"}.
 */
public final class ConfirmDialogHandlers {

    /** Open {@code hud_test} overlays, each pushed the world time once a second. */
    private static final Set<UiSession> HUD_TEST_SESSIONS = ConcurrentHashMap.newKeySet();
    private static int hudTestTicks;

    private ConfirmDialogHandlers() {
    }

    public static void registerAll() {
        // Purely visual check of layered clipping (client/ui/screens/ClipTestScreen.kt) — it has no
        // server-side state or events, but a screen still needs a handler to be openable at all.
        UiSessionHandlerRegistry.register("clip_test", (player, session) -> {
        });
        UiSessionHandlerRegistry.register("blur_test", (player, session) -> {
        });
        UiSessionHandlerRegistry.register("text_test", (player, session) -> {
        });
        UiSessionHandlerRegistry.register("image_test", (player, session) -> {
        });
        UiSessionHandlerRegistry.register("anim_test", (player, session) -> {
        });
        UiSessionHandlerRegistry.register("input_test", (player, session) -> {
        });
        UiSessionHandlerRegistry.register("item_test", (player, session) -> {
        });
        UiSessionHandlerRegistry.register("npc_test", (player, session) -> {
        });
        UiSessionHandlerRegistry.register("widgets_test", (player, session) -> {
        });

        // A HUD overlay fed live by the server (client/ui/screens/HudTestHud.kt).
        UiSessionHandlerRegistry.register("hud_test", (player, session) -> {
            session.putString("time", clockOf(player));
            HUD_TEST_SESSIONS.add(session);
            session.onClose(() -> HUD_TEST_SESSIONS.remove(session));
        });
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent event) -> {
            if (event.phase != TickEvent.Phase.END || HUD_TEST_SESSIONS.isEmpty() || ++hudTestTicks % 20 != 0) {
                return;
            }
            for (UiSession session : HUD_TEST_SESSIONS) {
                if (session.isOpen()) {
                    session.putString("time", clockOf(session.player()));
                }
            }
        });

        UiSessionHandlerRegistry.register("confirm_dialog", (player, session) -> {
            session.putString("message", "Really open the treasure vault?");
            session.onEvent(payload -> {
                String action = payload.getString("action");
                if ("confirm".equals(action) || "cancel".equals(action)) {
                    session.close();
                }
            });
        });
    }

    /** The in-game clock: day time 0 is 06:00. */
    private static String clockOf(ServerPlayer player) {
        long dayTime = player.level().getDayTime() % 24000L;
        long hours = (dayTime / 1000L + 6L) % 24L;
        long minutes = (dayTime % 1000L) * 60L / 1000L;
        return String.format(Locale.ROOT, "%02d:%02d", hours, minutes);
    }
}

package com.dimalab.storymodengine.common.ui.screens;

import com.dimalab.storymodengine.common.ui.UiSession;
import com.dimalab.storymodengine.common.ui.UiSessionHandlerRegistry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ConfirmDialogHandlers {

    private static final Set<UiSession> HUD_TEST_SESSIONS = ConcurrentHashMap.newKeySet();
    private static int hudTestTicks;

    private ConfirmDialogHandlers() {
    }

    public static void registerAll() {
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
        UiSessionHandlerRegistry.register("richtext_test", (player, session) -> {
        });
        UiSessionHandlerRegistry.register("shadow_test", (player, session) -> {
        });
        UiSessionHandlerRegistry.register("interaction_test", (player, session) -> {
        });
        UiSessionHandlerRegistry.register("font_test", (player, session) -> {
        });
        UiSessionHandlerRegistry.register("widgets2_test", (player, session) -> session.onEvent(payload -> {
            switch (payload.getString("action")) {
                case "hud_countdown" -> com.dimalab.storymodengine.common.ui.timer.TimerHudSystem.startCountdown(player, "test_countdown", 20.0, "Отсчёт");
                case "hud_stopwatch" -> com.dimalab.storymodengine.common.ui.timer.TimerHudSystem.startStopwatch(player, "test_stopwatch", "Секундомер");
                case "hud_clear" -> com.dimalab.storymodengine.common.ui.timer.TimerHudSystem.clear(player);
                default -> {
                }
            }
        }));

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

    private static String clockOf(ServerPlayer player) {
        long dayTime = player.level().getDayTime() % 24000L;
        long hours = (dayTime / 1000L + 6L) % 24L;
        long minutes = (dayTime % 1000L) * 60L / 1000L;
        return String.format(Locale.ROOT, "%02d:%02d", hours, minutes);
    }
}

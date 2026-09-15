package com.dimalab.storymodengine.common.ui;

import net.minecraft.server.level.ServerPlayer;

/**
 * Registered once per screen id into {@link UiSessionHandlerRegistry} at mod init — the plain-Java
 * home for a screen's server-side logic: seed the session's initial {@code UiData} and register
 * {@link UiSession#onEvent}/{@link UiSession#onClose} handlers. {@code .sme} never implements this
 * directly (it has no closure syntax); it only ever triggers {@link UiSessionManager#open} by name.
 */
@FunctionalInterface
public interface UiSessionHandler {

    void onOpen(ServerPlayer player, UiSession session);
}

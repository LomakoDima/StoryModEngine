package com.dimalab.storymodengine.common.editor;

import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.server.level.ServerPlayer;

public final class EditorPermissions {

    public static final int LEVEL = 2;
    public static final double MAX_DISTANCE = 64.0;

    private EditorPermissions() {
    }

    public static boolean allowed(ServerPlayer sender, String action) {
        if (sender == null) {
            return false;
        }
        if (!sender.hasPermissions(LEVEL)) {
            EngineLog.channel("Editor").warn("{} tried to {} without operator permissions — dropping", sender.getGameProfile().getName(), action);
            return false;
        }
        return true;
    }

    public static boolean inRange(ServerPlayer sender, double x, double y, double z) {
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
                && sender.distanceToSqr(x, y, z) <= MAX_DISTANCE * MAX_DISTANCE;
    }
}

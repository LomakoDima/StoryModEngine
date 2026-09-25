package com.dimalab.storymodengine.common.world;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.editor.EditorPermissions;
import com.dimalab.storymodengine.common.network.Network;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

@Packet
public record WorldSettingsApplyPacket(String action, String name, CompoundTag changes) implements ServerboundPacket, PacketHandler {

    public static final String APPLY = "apply";
    public static final String CLEANUP = "cleanup";
    public static final String SAVE_PRESET = "save_preset";
    public static final String DELETE_PRESET = "delete_preset";
    public static final String APPLY_PRESET = "apply_preset";

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        context.enqueue(() -> run(sender));
    }

    private void run(ServerPlayer sender) {
        if (!EditorPermissions.allowed(sender, "change world settings")) {
            return;
        }
        String message = "";
        WorldSettingsData data = WorldSettingsData.get(sender.getServer());
        String trimmed = name == null ? "" : name.strip();
        switch (action) {
            case APPLY -> WorldSettings.apply(sender, changes == null ? new CompoundTag() : changes);
            case CLEANUP -> message = "Удалено: " + WorldSettings.cleanup(sender, trimmed);
            case SAVE_PRESET -> {
                if (trimmed.isEmpty() || trimmed.length() > 48 || changes == null) {
                    message = "Неверное имя пресета";
                } else if (data.putPreset(trimmed, WorldSettings.sanitizePreset(changes))) {
                    message = "Пресет «" + trimmed + "» сохранён";
                } else {
                    message = "Слишком много пресетов (" + WorldSettingsData.MAX_PRESETS + ")";
                }
            }
            case DELETE_PRESET -> {
                data.removePreset(trimmed);
                message = "Пресет «" + trimmed + "» удалён";
            }
            case APPLY_PRESET -> message = WorldSettings.applyPreset(sender, trimmed) ? "Применён пресет «" + trimmed + "»" : "Нет пресета «" + trimmed + "»";
            default -> message = "Неизвестное действие " + action;
        }
        Network.sendToPlayer(sender, new WorldSettingsStatePacket(WorldSettings.snapshot(sender), message));
    }
}

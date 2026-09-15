package com.dimalab.storymodengine.client.editor.gizmo;

import com.dimalab.storymodengine.client.dialogue.DialogueContinueKeyMapping;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The transform gizmo's keys (see {@code PropGizmo}): turn it on and off, cycle Move → Rotate → Scale, and switch the
 * pointer between the mouse cursor and the crosshair. Defaults are keys vanilla leaves unbound; all can be rebound in
 * Controls like any other.
 */
@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class GizmoKeyMappings {

    public static final KeyMapping TOGGLE = new KeyMapping(
            "key.storymodengine.gizmo_toggle", InputConstants.Type.KEYSYM, InputConstants.KEY_K, DialogueContinueKeyMapping.CATEGORY);

    public static final KeyMapping MODE = new KeyMapping(
            "key.storymodengine.gizmo_mode", InputConstants.Type.KEYSYM, InputConstants.KEY_J, DialogueContinueKeyMapping.CATEGORY);

    public static final KeyMapping POINTER = new KeyMapping(
            "key.storymodengine.gizmo_pointer", InputConstants.Type.KEYSYM, InputConstants.KEY_H, DialogueContinueKeyMapping.CATEGORY);

    private GizmoKeyMappings() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE);
        event.register(MODE);
        event.register(POINTER);
    }
}

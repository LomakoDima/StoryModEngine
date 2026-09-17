package com.dimalab.storymodengine.client.dialogue;

import com.dimalab.storymodengine.api.dialogue.DialogueMode;
import com.dimalab.storymodengine.common.dialogue.DialogueWindowAnimation;
import com.dimalab.storymodengine.api.dialogue.TextRevealMode;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public record DialogueStyle(
        int backgroundColor,
        int borderColor,
        int speakerColor,
        int textColor,
        int choiceColor,
        int selectedChoiceColor,
        TextRevealMode revealMode,
        int charactersPerTick,
        DialogueWindowAnimation animation,
        int animationDurationMs,
        DialogueLayout layout,
        @Nullable ResourceLocation typingSound,
        int typingSoundEvery
) {
    public static final ResourceLocation TYPING_SOUND = new ResourceLocation("minecraft", "block.note_block.hat");

    private static final int NO_BORDER = 0x00FFFFFF;

    public static final DialogueStyle DEFAULT = new DialogueStyle(
            0x80000000, NO_BORDER, 0xFFFFD700, 0xFFE0E0E0, 0xFFAAAAAA, 0xFFFFFF55,
            TextRevealMode.TYPEWRITER, 2, DialogueWindowAnimation.FADE, 250, DialogueLayout.DEFAULT, TYPING_SOUND, 2);

    public static final DialogueStyle THOUGHT = new DialogueStyle(
            0x80101018, NO_BORDER, 0xFFAAAACC, 0xFFC0C0E0, 0xFFAAAAAA, 0xFFFFFF55,
            TextRevealMode.TYPEWRITER, 3, DialogueWindowAnimation.FADE, 250, DialogueLayout.DEFAULT, TYPING_SOUND, 3);

    public static final DialogueStyle WHISPER = new DialogueStyle(
            0x60000000, NO_BORDER, 0xFFAAAAAA, 0xFF999999, 0xFFAAAAAA, 0xFFFFFF55,
            TextRevealMode.TYPEWRITER, 2, DialogueWindowAnimation.FADE, 250, DialogueLayout.DEFAULT, null, 2);

    public static final DialogueStyle SHOUT = new DialogueStyle(
            0x90200000, NO_BORDER, 0xFFFFCC00, 0xFFFFEEEE, 0xFFAAAAAA, 0xFFFFFF55,
            TextRevealMode.TYPEWRITER, 1, DialogueWindowAnimation.NONE, 0, DialogueLayout.DEFAULT, TYPING_SOUND, 1);

    public static final DialogueStyle MUTTER = new DialogueStyle(
            0x80181414, NO_BORDER, 0xFF998888, 0xFFAA9999, 0xFFAAAAAA, 0xFFFFFF55,
            TextRevealMode.TYPEWRITER, 2, DialogueWindowAnimation.FADE, 250, DialogueLayout.DEFAULT, TYPING_SOUND, 2);

    public static DialogueStyle forMode(DialogueMode mode) {
        return switch (mode) {
            case NORMAL -> DEFAULT;
            case THOUGHT -> THOUGHT;
            case WHISPER -> WHISPER;
            case SHOUT -> SHOUT;
            case MUTTER -> MUTTER;
        };
    }
}

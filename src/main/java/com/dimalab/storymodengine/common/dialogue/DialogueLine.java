package com.dimalab.storymodengine.common.dialogue;

import com.dimalab.storymodengine.api.dialogue.DialogueMode;
import com.dimalab.storymodengine.api.dialogue.TextRevealMode;
public record DialogueLine(
        String speaker,
        String text,
        String portrait,
        String emotion,
        String voiceId,
        int durationTicks,
        TextRevealMode revealMode,
        Integer charactersPerTick,
        DialogueMode mode,
        DialogueWindowAnimation animation,
        Integer nameColor
) implements DialogueEntry {

    public DialogueLine(String speaker, String text) {
        this(speaker, text, null, null, null, 0, null, null, DialogueMode.NORMAL, null, null);
    }

    public DialogueLine withText(String value) {
        if (value == null || value.equals(text)) return this;
        return new DialogueLine(speaker, value, portrait, emotion, voiceId, durationTicks, revealMode, charactersPerTick, mode, animation, nameColor);
    }

    public static Builder builder(String speaker, String text) {
        return new Builder(speaker, text);
    }

    public static final class Builder {
        private final String speaker;
        private final String text;
        private String portrait;
        private String emotion;
        private String voiceId;
        private int durationTicks;
        private TextRevealMode revealMode;
        private Integer charactersPerTick;
        private DialogueMode mode = DialogueMode.NORMAL;
        private DialogueWindowAnimation animation;
        private Integer nameColor;

        private Builder(String speaker, String text) {
            this.speaker = speaker;
            this.text = text;
        }

        public Builder portrait(String portrait) {
            this.portrait = portrait;
            return this;
        }

        public Builder emotion(String emotion) {
            this.emotion = emotion;
            return this;
        }

        public Builder voiceId(String voiceId) {
            this.voiceId = voiceId;
            return this;
        }

        public Builder duration(int durationTicks) {
            this.durationTicks = durationTicks;
            return this;
        }

        public Builder revealMode(TextRevealMode revealMode) {
            this.revealMode = revealMode;
            return this;
        }

        public Builder charactersPerTick(int charactersPerTick) {
            this.charactersPerTick = charactersPerTick;
            return this;
        }

        public Builder mode(DialogueMode mode) {
            this.mode = mode;
            return this;
        }

        public Builder animation(DialogueWindowAnimation animation) {
            this.animation = animation;
            return this;
        }

        public Builder nameColor(int nameColor) {
            this.nameColor = nameColor;
            return this;
        }

        public DialogueLine build() {
            return new DialogueLine(speaker, text, portrait, emotion, voiceId, durationTicks, revealMode, charactersPerTick, mode, animation, nameColor);
        }
    }
}

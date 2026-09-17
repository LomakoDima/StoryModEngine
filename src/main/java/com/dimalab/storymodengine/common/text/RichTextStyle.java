package com.dimalab.storymodengine.common.text;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public record RichTextStyle(
        boolean bold,
        boolean italic,
        boolean underline,
        boolean strikethrough,
        boolean obfuscated,
        @Nullable Integer color,
        List<RichTextEffect> effects,
        float speed,
        @Nullable String font,
        @Nullable Outline outline,
        @Nullable Glow glow,
        @Nullable Shadow shadow
) {
    public static final RichTextStyle PLAIN = new RichTextStyle(false, false, false, false, false, null, List.of(), 1f, null, null, null, null);

    public record Outline(float width, int color) {
    }

    public record Glow(float radius, int color) {
    }

    public record Shadow(float x, float y, int color, float softness) {
    }

    public RichTextStyle withBold() {
        return new RichTextStyle(true, italic, underline, strikethrough, obfuscated, color, effects, speed, font, outline, glow, shadow);
    }

    public RichTextStyle withItalic() {
        return new RichTextStyle(bold, true, underline, strikethrough, obfuscated, color, effects, speed, font, outline, glow, shadow);
    }

    public RichTextStyle withUnderline() {
        return new RichTextStyle(bold, italic, true, strikethrough, obfuscated, color, effects, speed, font, outline, glow, shadow);
    }

    public RichTextStyle withStrikethrough() {
        return new RichTextStyle(bold, italic, underline, true, obfuscated, color, effects, speed, font, outline, glow, shadow);
    }

    public RichTextStyle withObfuscated() {
        return new RichTextStyle(bold, italic, underline, strikethrough, true, color, effects, speed, font, outline, glow, shadow);
    }

    public RichTextStyle withColor(int argb) {
        return new RichTextStyle(bold, italic, underline, strikethrough, obfuscated, argb, effects, speed, font, outline, glow, shadow);
    }

    public RichTextStyle withSpeed(float multiplier) {
        return new RichTextStyle(bold, italic, underline, strikethrough, obfuscated, color, effects, speed * multiplier, font, outline, glow, shadow);
    }

    public RichTextStyle withFont(String name) {
        return new RichTextStyle(bold, italic, underline, strikethrough, obfuscated, color, effects, speed, name, outline, glow, shadow);
    }

    public RichTextStyle withOutline(Outline value) {
        return new RichTextStyle(bold, italic, underline, strikethrough, obfuscated, color, effects, speed, font, value, glow, shadow);
    }

    public RichTextStyle withGlow(Glow value) {
        return new RichTextStyle(bold, italic, underline, strikethrough, obfuscated, color, effects, speed, font, outline, value, shadow);
    }

    public RichTextStyle withShadow(Shadow value) {
        return new RichTextStyle(bold, italic, underline, strikethrough, obfuscated, color, effects, speed, font, outline, glow, value);
    }

    public RichTextStyle withEffect(RichTextEffect effect) {
        List<RichTextEffect> next = new ArrayList<>(effects);
        next.add(effect);
        return new RichTextStyle(bold, italic, underline, strikethrough, obfuscated, color, List.copyOf(next), speed, font, outline, glow, shadow);
    }
}

package com.dimalab.storymodengine.common.text;

import java.util.List;

public record RichTextDocument(
        List<Span> spans,
        String plainText,
        int[] unitCodePoints,
        float[] unitSpeeds,
        int[] pauseTicks,
        List<Diagnostic> diagnostics
) {
    public static final int ICON = -1;

    public static final RichTextDocument EMPTY = new RichTextDocument(List.of(), "", new int[0], new float[0], new int[0], List.of());

    public int unitCount() {
        return unitCodePoints.length;
    }

    public sealed interface Span {
        RichTextStyle style();
    }

    public record Run(String text, RichTextStyle style) implements Span {
    }

    public record Icon(String itemId, int count, RichTextStyle style) implements Span {
    }

    public record Diagnostic(int offset, String message) {
    }
}

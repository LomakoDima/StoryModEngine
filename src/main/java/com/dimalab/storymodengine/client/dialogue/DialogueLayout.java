package com.dimalab.storymodengine.client.dialogue;

public record DialogueLayout(
        HorizontalAnchor horizontalAnchor,
        VerticalAnchor verticalAnchor,
        float maxWidthFraction,
        int margin,
        int padding,
        int offsetX,
        int offsetY
) {
    public static final DialogueLayout DEFAULT = new DialogueLayout(
            HorizontalAnchor.CENTER, VerticalAnchor.BOTTOM, 0.5f, 50, 8, 0, 0);

    public int resolveWidth(int screenWidth) {
        int maxWidth = Math.round(screenWidth * maxWidthFraction);
        return Math.min(maxWidth, Math.max(0, screenWidth - 2 * margin));
    }

    public int resolveX(int screenWidth, int boxWidth) {
        int base = switch (horizontalAnchor) {
            case LEFT -> margin;
            case CENTER -> (screenWidth - boxWidth) / 2;
            case RIGHT -> screenWidth - boxWidth - margin;
        };
        return base + offsetX;
    }

    public int resolveY(int screenHeight, int boxHeight) {
        int base = switch (verticalAnchor) {
            case TOP -> margin;
            case CENTER -> (screenHeight - boxHeight) / 2;
            case BOTTOM -> screenHeight - boxHeight - margin;
        };
        return base + offsetY;
    }
}

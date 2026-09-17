package com.dimalab.storymodengine.common.text;

public sealed interface RichTextEffect {

    record Wave(float amplitude, float speed, float frequency) implements RichTextEffect {
    }

    record Shake(float amplitude, float speed) implements RichTextEffect {
    }

    record Rainbow(float speed, float frequency) implements RichTextEffect {
    }

    record Gradient(int from, int to, float speed) implements RichTextEffect {
    }

    record Pulse(float speed, float min) implements RichTextEffect {
    }
}

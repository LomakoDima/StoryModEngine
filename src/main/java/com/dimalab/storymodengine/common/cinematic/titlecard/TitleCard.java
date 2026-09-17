package com.dimalab.storymodengine.common.cinematic.titlecard;

import com.dimalab.storymodengine.common.cinematic.state.TitleCardState;
import com.dimalab.storymodengine.common.cinematic.track.Track;
import com.dimalab.storymodengine.api.math.interp.Interpolators;
import net.minecraft.network.chat.Component;

import java.util.Objects;
import java.util.Optional;

public record TitleCard(Component title, Optional<Component> subtitle, int fadeInTicks, int holdTicks, int fadeOutTicks)
        implements Track<TitleCardState> {

    private static final int ELLIPSIS_STEP_TICKS = 10;
    private static final String ELLIPSIS = "...";

    public TitleCard {
        Objects.requireNonNull(title, "TitleCard title must not be null");
        subtitle = subtitle == null ? Optional.empty() : subtitle;
        fadeInTicks = Math.max(0, fadeInTicks);
        holdTicks = Math.max(0, holdTicks);
        fadeOutTicks = Math.max(0, fadeOutTicks);
    }

    public static Builder builder(Component title) {
        return new Builder(title);
    }

    public int totalTicks() {
        return fadeInTicks + holdTicks + fadeOutTicks;
    }

    @Override
    public TitleCardState evaluate(int tick, float partialTick) {
        float time = tick + partialTick;
        TitleCardPhase phase;
        float opacity;
        if (time < fadeInTicks) {
            phase = TitleCardPhase.FADE_IN;
            opacity = fadeInTicks == 0 ? 1f : Interpolators.FLOAT.interpolate(0f, 1f, time / fadeInTicks);
        } else if (time < fadeInTicks + holdTicks) {
            phase = TitleCardPhase.HOLD;
            opacity = 1f;
        } else if (time < totalTicks()) {
            phase = TitleCardPhase.FADE_OUT;
            float local = time - fadeInTicks - holdTicks;
            opacity = fadeOutTicks == 0 ? 0f : Interpolators.FLOAT.interpolate(1f, 0f, local / fadeOutTicks);
        } else {
            phase = TitleCardPhase.FADE_OUT;
            opacity = 0f;
        }
        return new TitleCardState(phase, opacity, animateEllipsis(title, tick), subtitle);
    }

    private static Component animateEllipsis(Component title, int tick) {
        String plain = title.getString();
        if (!plain.endsWith(ELLIPSIS)) {
            return title;
        }
        String base = plain.substring(0, plain.length() - ELLIPSIS.length());
        int dotCount = (tick / ELLIPSIS_STEP_TICKS) % 3 + 1;
        return Component.literal(base + ".".repeat(dotCount)).setStyle(title.getStyle());
    }

    public static final class Builder {

        private static final int DEFAULT_FADE_IN = 20;
        private static final int DEFAULT_HOLD = 60;
        private static final int DEFAULT_FADE_OUT = 20;

        private final Component title;
        private Optional<Component> subtitle = Optional.empty();
        private int fadeInTicks = DEFAULT_FADE_IN;
        private int holdTicks = DEFAULT_HOLD;
        private int fadeOutTicks = DEFAULT_FADE_OUT;

        private Builder(Component title) {
            this.title = Objects.requireNonNull(title, "TitleCard title must not be null");
        }

        public Builder subtitle(Component subtitle) {
            this.subtitle = Optional.ofNullable(subtitle);
            return this;
        }

        public Builder fadeIn(int ticks) {
            this.fadeInTicks = ticks;
            return this;
        }

        public Builder hold(int ticks) {
            this.holdTicks = ticks;
            return this;
        }

        public Builder fadeOut(int ticks) {
            this.fadeOutTicks = ticks;
            return this;
        }

        public TitleCard build() {
            if (fadeInTicks < 0 || holdTicks < 0 || fadeOutTicks < 0) {
                throw new IllegalStateException("TitleCard '" + title.getString() + "': durations must not be negative");
            }
            if (fadeInTicks + holdTicks + fadeOutTicks <= 0) {
                throw new IllegalStateException("TitleCard '" + title.getString() + "': total duration must be positive");
            }
            return new TitleCard(title, subtitle, fadeInTicks, holdTicks, fadeOutTicks);
        }
    }
}

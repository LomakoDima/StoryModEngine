package com.dimalab.storymodengine.common.cinematic.state;

import com.dimalab.storymodengine.common.cinematic.titlecard.TitleCardPhase;
import net.minecraft.network.chat.Component;

import java.util.Optional;

public record TitleCardState(TitleCardPhase phase, float opacity, Component title, Optional<Component> subtitle) {
}

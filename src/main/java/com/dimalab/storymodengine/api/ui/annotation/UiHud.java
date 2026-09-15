package com.dimalab.storymodengine.api.ui.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a Kotlin top-level function {@code () -> UiHudDefinition} as a registrable HUD overlay — composed UI drawn over
 * the game without opening a screen. Found at client startup the same way {@link UiScreen} is (see
 * {@code UiScreenDiscovery}), and shown with {@code show_hud "id"} from a script or {@code /sme ui hud show <id>}.
 *
 * <p>Required shape (violations are skipped with a warning at discovery time, never a hard crash):
 * {@code public static}, zero parameters, return type {@code UiHudDefinition}.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface UiHud {

    String value();
}

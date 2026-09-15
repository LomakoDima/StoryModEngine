package com.dimalab.storymodengine.api.ui.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a Kotlin top-level function {@code () -> UiScreenDefinition} as a registrable UI screen.
 * {@code UiScreenDiscovery} finds every such function in a mod's own jar via Forge's {@code
 * ModFileScanData} — byte-for-byte the same shape {@code StoryCommandDiscovery} already uses for
 * {@code @StoryCommand}, just targeting this annotation instead. A Kotlin top-level function
 * compiles to a real {@code public static} method on an auto-generated {@code <FileName>Kt} class,
 * so it is discoverable and invokable through ordinary Java reflection with no special-casing.
 *
 * <p>Required shape (violations are skipped with a warning at discovery time, never a hard crash):
 * {@code public static}, zero parameters, return type {@code UiScreenDefinition}.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface UiScreen {

    String value();
}

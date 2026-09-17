package com.dimalab.storymodengine.api.capabilities.annotation;

import com.dimalab.storymodengine.api.capabilities.SyncAudience;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Capability {

    boolean sync() default false;

    SyncAudience audience() default SyncAudience.AUTO;
}

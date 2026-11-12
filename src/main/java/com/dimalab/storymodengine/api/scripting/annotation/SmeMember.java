package com.dimalab.storymodengine.api.scripting.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface SmeMember {

    String on() default "";

    String value();

    boolean property() default false;

    String doc() default "";
}

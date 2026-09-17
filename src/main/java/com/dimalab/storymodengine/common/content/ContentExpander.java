package com.dimalab.storymodengine.common.content;

@FunctionalInterface
public interface ContentExpander<T> {

    void expand(ExpansionContext<T> context);
}

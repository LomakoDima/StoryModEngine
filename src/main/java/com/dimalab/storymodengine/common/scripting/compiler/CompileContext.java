package com.dimalab.storymodengine.common.scripting.compiler;

import com.dimalab.storymodengine.common.scripting.ast.SmeValueType;
import com.dimalab.storymodengine.common.scripting.ast.StoryNode;

import java.util.Map;

public final class CompileContext {

    private final String file;
    private final StoryNode story;
    private final Map<String, SmeValueType> varTypes;

    public CompileContext(String file, StoryNode story, Map<String, SmeValueType> varTypes) {
        this.file = file;
        this.story = story;
        this.varTypes = varTypes;
    }

    public String file() {
        return file;
    }

    public StoryNode story() {
        return story;
    }

    public boolean isVariable(String varName) {
        return varTypes.containsKey(varName);
    }

    public SmeValueType typeOf(String varName) {
        return varTypes.getOrDefault(varName, SmeValueType.STRING);
    }
}

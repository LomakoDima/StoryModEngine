package com.dimalab.storymodengine.common.quest.json;

import com.dimalab.storymodengine.common.quest.objective.Objective;
import com.google.gson.JsonObject;

@FunctionalInterface
public interface ObjectiveJsonParser {
    Objective parse(JsonObject o);
}

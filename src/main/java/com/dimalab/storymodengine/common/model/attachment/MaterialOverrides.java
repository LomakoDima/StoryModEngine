package com.dimalab.storymodengine.common.model.attachment;

import com.dimalab.storymodengine.api.capabilities.EntityCapability;

import java.util.LinkedHashMap;
import java.util.Map;

public final class MaterialOverrides implements EntityCapability {

    public Map<String, MaterialOverride> byName = new LinkedHashMap<>();
}

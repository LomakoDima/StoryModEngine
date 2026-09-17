package com.dimalab.storymodengine.common.model.attachment;

import com.dimalab.storymodengine.api.capabilities.annotation.Capability;
import com.dimalab.storymodengine.common.capabilities.CapabilityData;

public final class MaterialOverrideCapabilities {

    @Capability(sync = true)
    public static final CapabilityData<MaterialOverrides> OVERRIDES = CapabilityData.of(MaterialOverrides::new);

    private MaterialOverrideCapabilities() {
    }
}

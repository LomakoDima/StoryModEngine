package com.dimalab.storymodengine.common.model.attachment;

import com.dimalab.storymodengine.api.capabilities.annotation.Capability;
import com.dimalab.storymodengine.common.capabilities.CapabilityData;

public final class ModelAttachCapabilities {

    @Capability(sync = true)
    public static final CapabilityData<ModelAttachment> MODEL_ATTACHMENT = CapabilityData.of(ModelAttachment::new);

    private ModelAttachCapabilities() {
    }
}

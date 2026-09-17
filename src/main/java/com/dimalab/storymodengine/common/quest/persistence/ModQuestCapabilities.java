package com.dimalab.storymodengine.common.quest.persistence;

import com.dimalab.storymodengine.common.capabilities.CapabilityData;
import com.dimalab.storymodengine.api.capabilities.annotation.Capability;

public final class ModQuestCapabilities {

    @Capability(sync = true)
    public static final CapabilityData<QuestProgressData> PROGRESS_DATA = CapabilityData.of(QuestProgressData::new);

    private ModQuestCapabilities() {
    }
}

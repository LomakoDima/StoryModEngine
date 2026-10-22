package com.dimalab.storymodengine.client.model.locomotion

import com.dimalab.storymodengine.client.model.ModelInstance

object HumanoidLocomotion {

    @JvmStatic
    fun create(instance: ModelInstance): LocomotionState? {
        val roles = instance.definition().metadata().humanoid() ?: return null
        if (roles.profile() != LocomotionConfig.ALS_PROFILE) return null
        val state = LocomotionState(roles)
        instance.addModifier(LegIk(state))
        instance.addModifier(MantleHands(state))
        return state
    }
}

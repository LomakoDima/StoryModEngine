package com.dimalab.storymodengine.client.runtime

import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.runtime.SmeRuntime

object SmeRuntimeDomains {

    @JvmStatic
    fun install() {
        SmeRuntimeClient.install()
        SmeRuntime.register(VfxDomain)
        SmeRuntime.register(PrefabDomain)
        SmeRuntime.register(TextureDomain)
        SmeRuntime.register(ModelDomain)
        SmeRuntime.register(AnimationLibraryDomain)
        SmeProjectWatcher.start(com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.ensure())
        EngineLog.channel("Runtime").info("Домены горячей перезагрузки: {}", SmeRuntime.domains(com.dimalab.storymodengine.common.runtime.SmeSide.CLIENT).joinToString { it.id })
    }
}

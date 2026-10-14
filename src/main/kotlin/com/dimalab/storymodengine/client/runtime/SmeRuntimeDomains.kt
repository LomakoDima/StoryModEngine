package com.dimalab.storymodengine.client.runtime

import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.runtime.SmeRuntime

object SmeRuntimeDomains {

    @JvmStatic
    fun install() {
        SmeRuntimeClient.install()
        com.dimalab.storymodengine.common.runtime.SmeDomainDiscovery.run(true)
        ClientAssetFallback.install()
        SmeProjectWatcher.start(com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.ensure())
        EngineLog.channel("Runtime").info("Домены горячей перезагрузки: {}", SmeRuntime.domains(com.dimalab.storymodengine.common.runtime.SmeSide.CLIENT).joinToString { it.id })
    }
}

package com.dimalab.storymodengine.client.runtime

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.runtime.SmeChange
import com.dimalab.storymodengine.common.runtime.SmeRuntime
import com.dimalab.storymodengine.common.runtime.SmeRuntimeReport
import com.dimalab.storymodengine.common.runtime.SmeRuntimeReporter
import com.dimalab.storymodengine.common.runtime.SmeSide
import net.minecraft.client.Minecraft

object SmeRuntimeClient : SmeRuntimeReporter {

    var pendingFull by mutableStateOf(0)
        private set

    var pendingData by mutableStateOf(0)
        private set

    var reloading by mutableStateOf(false)
        private set

    var conflict by mutableStateOf<net.minecraft.resources.ResourceLocation?>(null)

    val conflictTitle: String
        get() = conflict?.let { com.dimalab.storymodengine.common.runtime.SmeLiveSession.owner(it)?.liveTitle ?: it.path } ?: ""

    fun resolveConflictPull() {
        val id = conflict ?: return
        conflict = null
        com.dimalab.storymodengine.common.runtime.SmeLiveSession.owner(id)?.pullFromDisk()
    }

    fun resolveConflictKeep() {
        conflict = null
    }

    fun install() {
        SmeRuntime.reporter = this
    }

    override fun report(report: SmeRuntimeReport) {
        Minecraft.getInstance().execute { present(report) }
    }

    private fun present(report: SmeRuntimeReport) {
        if (report.conflicts.isNotEmpty() && conflict == null) {
            conflict = report.conflicts.first().id
        }
        if (report.failed.isNotEmpty()) {
            EditorNotifications.error(
                "Не применилось: ${report.failed.size}",
                report.failed.joinToString { it.id.path.substringAfterLast('/') },
            )
        }
        if (report.needsFull.isNotEmpty()) {
            if (report.side == SmeSide.CLIENT) pendingFull += report.needsFull.size else pendingData += report.needsFull.size
            val what = report.needsFull.joinToString(limit = 3) { it.id.path.substringAfterLast('/') }
            EditorNotifications.warning(
                if (report.side == SmeSide.CLIENT) "Нужна полная перезагрузка" else "Нужна перезагрузка данных",
                "$what — откройте меню движка и нажмите перезагрузку",
            )
            return
        }
        if (report.applied > 0) {
            EditorNotifications.success("Применено: ${report.applied}", report.domains.joinToString())
        }
    }

    fun fullReload() {
        if (reloading) return
        reloading = true
        pendingFull = 0
        pendingData = 0
        ProjectPack.reload {
            reloading = false
            EditorNotifications.success("Перезагружено", "Ресурсы обновлены")
        }
    }

    fun dataReload() {
        val server = Minecraft.getInstance().singleplayerServer
        if (server == null) {
            EditorNotifications.info("Нужен /reload", "Данные обновятся после перезагрузки на сервере")
            return
        }
        if (reloading) return
        reloading = true
        pendingData = 0
        server.execute {
            server.reloadResources(server.packRepository.selectedIds.toList()).whenComplete { _, error ->
                Minecraft.getInstance().execute {
                    reloading = false
                    if (error != null) {
                        EngineLog.channel("Runtime").error("Не удалось перезагрузить данные", error)
                        EditorNotifications.error("Перезагрузка данных не удалась", error.message ?: error.toString())
                    } else {
                        EditorNotifications.success("Данные перезагружены", "Рецепты и истории обновлены")
                    }
                }
            }
        }
    }

    fun pump() {
        SmeRuntime.pump(SmeSide.CLIENT)
    }

    fun notifyChanged(change: SmeChange) {
        SmeRuntime.notify(change)
    }
}

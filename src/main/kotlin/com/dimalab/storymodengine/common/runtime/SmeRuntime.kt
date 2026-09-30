package com.dimalab.storymodengine.common.runtime

import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.PackType
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap

object SmeRuntime {

    const val DEBOUNCE_MILLIS = 120L

    private val domains = ArrayList<SmeReloadDomain>()
    private val pending = ConcurrentHashMap<String, SmeChange>()

    var reporter: SmeRuntimeReporter? = null

    var enabled = true

    fun register(domain: SmeReloadDomain) {
        synchronized(domains) {
            domains.removeAll { it.id == domain.id && it.side == domain.side }
            domains += domain
        }
    }

    fun domains(side: SmeSide): List<SmeReloadDomain> = synchronized(domains) { domains.filter { it.side == side } }

    fun notify(change: SmeChange) {
        pending[change.key] = change
    }

    fun notify(id: ResourceLocation, packType: PackType, path: Path? = null, deleted: Boolean = false) {
        notify(SmeChange(id, packType, path, deleted))
    }

    fun pump(side: SmeSide) {
        if (!enabled || pending.isEmpty()) {
            return
        }
        val now = System.currentTimeMillis()
        val batch = ArrayList<SmeChange>()
        for (change in pending.values) {
            if (change.side != side) continue
            if (now - change.stamp < DEBOUNCE_MILLIS) continue
            batch += change
        }
        if (batch.isEmpty()) {
            return
        }
        for (change in batch) pending.remove(change.key, change)
        apply(batch, side)
    }

    fun applyNow(change: SmeChange): SmeApply {
        pending.remove(change.key)
        val candidates = domains(change.side)
        for (domain in candidates) {
            if (!domain.accepts(change)) continue
            return runDomain(domain, change)
        }
        return SmeApply.NEEDS_FULL
    }

    private fun apply(batch: List<SmeChange>, side: SmeSide) {
        val candidates = domains(side)
        var applied = 0
        val touched = LinkedHashSet<String>()
        val failed = ArrayList<SmeChange>()
        val needsFull = ArrayList<SmeChange>()
        val conflicts = ArrayList<SmeChange>()
        for (change in batch) {
            if (!change.live && SmeLiveSession.owned(change.id)) {
                conflicts += change
                continue
            }
            var result = SmeApply.NEEDS_FULL
            for (domain in candidates) {
                if (!domain.accepts(change)) continue
                result = runDomain(domain, change)
                if (result != SmeApply.NOT_MINE) {
                    if (result == SmeApply.APPLIED) touched += domain.title
                    break
                }
            }
            when (result) {
                SmeApply.APPLIED -> applied++
                SmeApply.FAILED -> failed += change
                else -> needsFull += change
            }
        }
        if (applied > 0) {
            EngineLog.channel("Runtime").info("Горячо применено: {} ({})", applied, touched.joinToString())
        }
        reporter?.report(SmeRuntimeReport(applied, touched, failed, needsFull, side, conflicts))
    }

    private fun runDomain(domain: SmeReloadDomain, change: SmeChange): SmeApply = try {
        domain.apply(change)
    } catch (e: Exception) {
        EngineLog.channel("Runtime").error("Домен ${domain.id} не смог применить $change", e)
        SmeApply.FAILED
    }
}

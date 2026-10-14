package com.dimalab.storymodengine.common.runtime

import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.PackType
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap

object SmeRuntime {

    const val DEBOUNCE_MILLIS = 120L
    const val SETTLE_MILLIS = 150L
    val RETRY_DELAYS = longArrayOf(250L, 500L, 1000L, 2000L)

    private class FileState(val size: Long, val modified: Long, val since: Long)

    private val domains = ArrayList<SmeReloadDomain>()
    private val fallbacks = ConcurrentHashMap<SmeSide, SmeReloadDomain>()
    private val pending = ConcurrentHashMap<String, SmeChange>()
    private val fileStates = ConcurrentHashMap<String, FileState>()
    private val groups = ThreadLocal<LinkedHashMap<SmeApplyGroup, MutableList<SmeChange>>?>()
    private val current = ThreadLocal<SmeChange?>()
    private val reason = ThreadLocal<String?>()

    var reporter: SmeRuntimeReporter? = null

    @Volatile
    var enabled = true

    @Volatile
    var applying = false
        private set

    val pendingCount: Int get() = pending.size

    fun pending(side: SmeSide): Int = pending.values.count { it.side == side }

    fun register(domain: SmeReloadDomain) {
        synchronized(domains) {
            domains.removeAll { it.id == domain.id && it.side == domain.side }
            domains += domain
        }
    }

    fun domains(side: SmeSide): List<SmeReloadDomain> = synchronized(domains) { domains.filter { it.side == side } }

    fun fallback(domain: SmeReloadDomain) {
        fallbacks[domain.side] = domain
    }

    fun notify(change: SmeChange) {
        pending[change.key] = change
        fileStates.remove(change.key)
    }

    fun notify(id: ResourceLocation, packType: PackType, path: Path? = null, deleted: Boolean = false) {
        notify(SmeChange(id, packType, path, deleted))
    }

    fun defer(group: SmeApplyGroup) {
        val change = current.get()
        val batch = groups.get()
        if (batch == null || change == null) {
            group.run(listOfNotNull(change))
            return
        }
        batch.getOrPut(group) { ArrayList() } += change
    }

    fun fail(message: String): SmeApply {
        reason.set(message)
        return SmeApply.FAILED
    }

    fun retryFailed(entry: SmeJournalEntry) {
        val change = entry.change ?: return
        notify(SmeChange(change.id, change.packType, change.path, change.deleted, System.currentTimeMillis(), change.payload, change.live))
    }

    fun pump(side: SmeSide) {
        if (!enabled || pending.isEmpty()) return
        val now = System.currentTimeMillis()
        val batch = ArrayList<SmeChange>()
        for (change in pending.values) {
            if (change.side != side) continue
            if (now - change.stamp < DEBOUNCE_MILLIS) continue
            if (!settled(change, now)) continue
            batch += change
        }
        if (batch.isEmpty()) return
        for (change in batch) pending.remove(change.key, change)
        apply(batch, side)
    }

    private fun settled(change: SmeChange, now: Long): Boolean {
        val path = change.path ?: return true
        if (change.deleted) return true
        val size: Long
        val modified: Long
        try {
            size = Files.size(path)
            modified = Files.getLastModifiedTime(path).toMillis()
        } catch (e: Exception) {
            return true
        }
        val state = fileStates[change.key]
        if (state == null || state.size != size || state.modified != modified) {
            fileStates[change.key] = FileState(size, modified, now)
            return false
        }
        if (now - state.since < SETTLE_MILLIS) return false
        fileStates.remove(change.key)
        return true
    }

    fun applyNow(change: SmeChange): SmeApply {
        pending.remove(change.key)
        return apply(listOf(change), change.side)[change.key] ?: SmeApply.NEEDS_FULL
    }

    private fun apply(batch: List<SmeChange>, side: SmeSide): Map<String, SmeApply> {
        val candidates = domains(side)
        val results = LinkedHashMap<String, SmeApply>()
        var applied = 0
        var retrying = 0
        val touched = LinkedHashSet<String>()
        val failed = ArrayList<SmeChange>()
        val needsFull = ArrayList<SmeChange>()
        val conflicts = ArrayList<SmeChange>()
        val requested = LinkedHashMap<SmeApplyGroup, MutableList<SmeChange>>()
        applying = true
        groups.set(requested)
        try {
            for (change in batch) {
                if (!change.live && SmeLiveSession.owned(change.id)) {
                    conflicts += change
                    journal(change, side, "—", SmeJournalResult.CONFLICT, 0.0, "открыт с живыми правками")
                    continue
                }
                var result = SmeApply.NEEDS_FULL
                var used: SmeReloadDomain? = null
                var millis = 0.0
                for (domain in candidates) {
                    if (!domain.accepts(change)) continue
                    current.set(change)
                    reason.remove()
                    val start = System.nanoTime()
                    result = runDomain(domain, change)
                    millis = (System.nanoTime() - start) / 1_000_000.0
                    if (result != SmeApply.NOT_MINE) {
                        used = domain
                        SmeRuntimeJournal.recordDomain(domain, result != SmeApply.FAILED, millis, reason.get())
                        break
                    }
                }
                val fallback = fallbacks[side]
                if (used == null && fallback != null && fallback.accepts(change)) {
                    current.set(change)
                    reason.remove()
                    val start = System.nanoTime()
                    result = runDomain(fallback, change)
                    millis = (System.nanoTime() - start) / 1_000_000.0
                    if (result != SmeApply.NOT_MINE) {
                        used = fallback
                        SmeRuntimeJournal.recordDomain(fallback, result != SmeApply.FAILED, millis, reason.get())
                    } else {
                        result = SmeApply.NEEDS_FULL
                    }
                }
                current.remove()
                results[change.key] = result
                val domainTitle = used?.title ?: "—"
                when (result) {
                    SmeApply.APPLIED -> {
                        applied++
                        if (used != null) touched += used.title
                        val queued = requested.values.any { list -> list.any { it === change } }
                        journal(change, side, domainTitle, if (queued) SmeJournalResult.QUEUED else SmeJournalResult.APPLIED, millis, null)
                    }
                    SmeApply.FAILED -> {
                        val error = reason.get()
                        if (change.path != null && change.attempt < RETRY_DELAYS.size && !change.live) {
                            val retry = change.retry(System.currentTimeMillis() + RETRY_DELAYS[change.attempt] - DEBOUNCE_MILLIS)
                            pending.putIfAbsent(change.key, retry)
                            retrying++
                            journal(change, side, domainTitle, SmeJournalResult.RETRY, millis, error)
                        } else {
                            failed += change
                            journal(change, side, domainTitle, SmeJournalResult.FAILED, millis, error)
                        }
                    }
                    else -> {
                        needsFull += change
                        journal(change, side, domainTitle, SmeJournalResult.NEEDS_FULL, millis, null)
                    }
                }
            }
        } finally {
            groups.remove()
            reason.remove()
        }
        val ranGroups = LinkedHashSet<String>()
        for ((group, changes) in requested) {
            val start = System.nanoTime()
            try {
                group.run(changes)
                ranGroups += group.title
                SmeRuntimeJournal.recordGroup(group, side, true, (System.nanoTime() - start) / 1_000_000.0, null)
            } catch (e: Exception) {
                EngineLog.channel("Runtime").error("Группа ${group.id} не выполнилась", e)
                SmeRuntimeJournal.recordGroup(group, side, false, (System.nanoTime() - start) / 1_000_000.0, e.toString())
                failed += changes
            }
        }
        applying = false
        if (applied > 0) {
            EngineLog.channel("Runtime").info("Горячо применено: {} ({})", applied, touched.joinToString())
        }
        reporter?.report(SmeRuntimeReport(applied, touched, failed, needsFull, side, conflicts, ranGroups, retrying))
        return results
    }

    private fun journal(change: SmeChange, side: SmeSide, domain: String, result: SmeJournalResult, millis: Double, error: String?) {
        SmeRuntimeJournal.record(SmeJournalEntry(System.currentTimeMillis(), side, change.id.toString(), domain, result, millis, error, change))
    }

    private fun runDomain(domain: SmeReloadDomain, change: SmeChange): SmeApply = try {
        domain.apply(change)
    } catch (e: Exception) {
        EngineLog.channel("Runtime").error("Домен ${domain.id} не смог применить $change", e)
        reason.set(e.toString())
        SmeApply.FAILED
    }
}

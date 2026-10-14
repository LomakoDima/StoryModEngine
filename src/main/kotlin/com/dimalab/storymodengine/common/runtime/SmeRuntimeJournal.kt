package com.dimalab.storymodengine.common.runtime

import java.util.ArrayDeque

enum class SmeJournalResult(val title: String) {
    APPLIED("применено"),
    QUEUED("в группе"),
    RETRY("повтор"),
    FAILED("ошибка"),
    NEEDS_FULL("нужна перезагрузка"),
    CONFLICT("конфликт"),
    IGNORED("пропущено"),
}

class SmeJournalEntry(
    val time: Long,
    val side: SmeSide,
    val file: String,
    val domain: String,
    val result: SmeJournalResult,
    val millis: Double,
    val error: String?,
    val change: SmeChange?,
)

class SmeDomainStats(val id: String, val title: String, val side: SmeSide) {
    @Volatile var applied = 0
    @Volatile var failed = 0
    @Volatile var totalMillis = 0.0
    @Volatile var lastError: String? = null
    @Volatile var lastTime = 0L

    val averageMillis: Double get() = if (applied + failed == 0) 0.0 else totalMillis / (applied + failed)
}

object SmeRuntimeJournal {

    const val CAPACITY = 500

    private val entries = ArrayDeque<SmeJournalEntry>()
    private val stats = LinkedHashMap<String, SmeDomainStats>()

    @Volatile
    var version = 0
        private set

    fun record(entry: SmeJournalEntry) {
        synchronized(entries) {
            entries.addLast(entry)
            while (entries.size > CAPACITY) entries.removeFirst()
        }
        version++
    }

    fun recordDomain(domain: SmeReloadDomain, ok: Boolean, millis: Double, error: String?) = recordStats(domain.id, domain.title, domain.side, ok, millis, error)

    fun recordGroup(group: SmeApplyGroup, side: SmeSide, ok: Boolean, millis: Double, error: String?) = recordStats("group:" + group.id, group.title, side, ok, millis, error)

    private fun recordStats(id: String, title: String, side: SmeSide, ok: Boolean, millis: Double, error: String?) {
        val key = side.name + "|" + id
        val stat = synchronized(stats) { stats.getOrPut(key) { SmeDomainStats(id, title, side) } }
        if (ok) stat.applied++ else stat.failed++
        stat.totalMillis += millis
        stat.lastTime = System.currentTimeMillis()
        if (!ok) stat.lastError = error
        version++
    }

    fun entries(): List<SmeJournalEntry> = synchronized(entries) { entries.toList() }

    fun stats(): List<SmeDomainStats> = synchronized(stats) { stats.values.toList() }

    fun clear() {
        synchronized(entries) { entries.clear() }
        version++
    }
}

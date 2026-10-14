package com.dimalab.storymodengine.common.runtime

import com.dimalab.storymodengine.api.runtime.SmeRuntimeDomain
import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.Util
import net.minecraft.server.MinecraftServer
import net.minecraft.server.ServerAdvancementManager
import net.minecraft.server.ServerFunctionLibrary
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.resources.MultiPackResourceManager
import net.minecraft.server.packs.resources.PreparableReloadListener
import net.minecraft.server.packs.resources.SimpleReloadInstance
import net.minecraft.tags.TagManager
import net.minecraft.util.Unit
import net.minecraft.world.level.storage.loot.LootDataManager
import java.util.EnumSet
import java.util.concurrent.CompletableFuture

enum class SmeDataGroup(val title: String) {
    LOOT("лут"),
    FUNCTIONS("функции"),
    ADVANCEMENTS("достижения"),
    TAGS("теги"),
    STRUCTURES("структуры"),
}

data class SmeDataReload(val group: SmeDataGroup) : SmeApplyGroup {
    override val id: String get() = "data_" + group.name.lowercase()
    override val title: String get() = "Данные: " + group.title

    override fun run(changes: List<SmeChange>) {
        SmeDataReloader.request(EnumSet.of(group))
    }
}

object SmeDataReloader {

    private val queued = EnumSet.noneOf(SmeDataGroup::class.java)
    private var inFlight = false

    @Volatile
    var running = false
        private set

    fun request(groups: Set<SmeDataGroup>) {
        val server = SmeServerRuntime.server ?: return
        if (!server.isSameThread) {
            server.execute { request(groups) }
            return
        }
        queued += groups
        if (!inFlight) start(server)
    }

    private fun start(server: MinecraftServer) {
        val groups = EnumSet.copyOf(queued)
        queued.clear()
        inFlight = true
        running = true
        val started = System.nanoTime()
        try {
            val repository = server.packRepository
            val project = repository.availableIds.firstOrNull { it.endsWith("project_data") }
            if (project != null && project !in repository.selectedIds) {
                repository.setSelected(repository.selectedIds + project)
            }
            val manager = MultiPackResourceManager(PackType.SERVER_DATA, repository.openAllSelected())
            val managers = server.serverResources.managers()
            val listeners = managers.listeners().filter { matches(it, groups) }
            val instance = SimpleReloadInstance.create(
                manager, listeners, Util.backgroundExecutor(), server, CompletableFuture.completedFuture(Unit.INSTANCE), false,
            )
            instance.done().whenComplete { _, error ->
                server.execute {
                    try {
                        if (error == null) post(server, groups, manager)
                    } finally {
                        runCatching { manager.close() }
                        finish(server, groups, error, started)
                    }
                }
            }
        } catch (e: Exception) {
            finish(server, groups, e, started)
        }
    }

    private fun post(server: MinecraftServer, groups: Set<SmeDataGroup>, manager: MultiPackResourceManager) {
        val managers = server.serverResources.managers()
        if (SmeDataGroup.TAGS in groups) managers.updateRegistryTags(server.registryAccess())
        if (SmeDataGroup.FUNCTIONS in groups) server.functions.replaceLibrary(managers.functionLibrary)
        if (SmeDataGroup.STRUCTURES in groups) server.structureManager.onResourceManagerReload(manager)
        if (SmeDataGroup.TAGS in groups || SmeDataGroup.ADVANCEMENTS in groups) server.playerList.reloadResources()
    }

    private fun finish(server: MinecraftServer, groups: Set<SmeDataGroup>, error: Throwable?, started: Long) {
        val millis = (System.nanoTime() - started) / 1_000_000.0
        val title = groups.joinToString { it.title }
        if (error == null) {
            EngineLog.channel("Runtime").info("Частичная перезагрузка данных ({}) за {} мс", title, "%.0f".format(millis))
        } else {
            EngineLog.channel("Runtime").error("Частичная перезагрузка данных ($title) не удалась", error)
        }
        SmeRuntimeJournal.record(
            SmeJournalEntry(
                System.currentTimeMillis(), SmeSide.SERVER, "данные: $title", "Данные сервера",
                if (error == null) SmeJournalResult.APPLIED else SmeJournalResult.FAILED, millis, error?.toString(), null,
            ),
        )
        inFlight = false
        running = false
        if (queued.isNotEmpty()) start(server)
    }

    private fun matches(listener: PreparableReloadListener, groups: Set<SmeDataGroup>): Boolean = when (listener) {
        is LootDataManager -> SmeDataGroup.LOOT in groups
        is ServerFunctionLibrary -> SmeDataGroup.FUNCTIONS in groups
        is ServerAdvancementManager -> SmeDataGroup.ADVANCEMENTS in groups
        is TagManager -> SmeDataGroup.TAGS in groups
        else -> false
    }

    fun groupOf(path: String): SmeDataGroup? = when {
        path.startsWith("loot_tables/") || path.startsWith("predicates/") || path.startsWith("item_modifiers/") -> SmeDataGroup.LOOT
        path.startsWith("functions/") -> SmeDataGroup.FUNCTIONS
        path.startsWith("advancements/") -> SmeDataGroup.ADVANCEMENTS
        path.startsWith("tags/") -> SmeDataGroup.TAGS
        path.startsWith("structures/") && path.endsWith(".nbt") -> SmeDataGroup.STRUCTURES
        else -> null
    }
}

@SmeRuntimeDomain
object DataDomain : SmeReloadDomain {
    override val id = "data"
    override val title = "Данные сервера"
    override val side = SmeSide.SERVER

    override fun accepts(change: SmeChange): Boolean =
        change.packType == PackType.SERVER_DATA && SmeDataReloader.groupOf(change.id.path) != null

    override fun apply(change: SmeChange): SmeApply {
        val group = SmeDataReloader.groupOf(change.id.path) ?: return SmeApply.NOT_MINE
        if (SmeServerRuntime.server == null) return SmeApply.NEEDS_FULL
        SmeRuntime.defer(SmeDataReload(group))
        return SmeApply.APPLIED
    }
}

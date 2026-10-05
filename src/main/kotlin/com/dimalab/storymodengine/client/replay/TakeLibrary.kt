package com.dimalab.storymodengine.client.replay

import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.replay.TakeModel
import com.dimalab.storymodengine.common.replay.format.SmeReplay
import com.dimalab.storymodengine.common.replay.format.TakeSummary
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

object TakeLibrary {

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "SME Replay Load").also { it.isDaemon = true }
    }
    private val loads = ConcurrentHashMap<ResourceLocation, CompletableFuture<TakeModel>>()
    private val summaries = ConcurrentHashMap<ResourceLocation, Result<TakeSummary>>()

    @JvmStatic
    fun parse(text: String?): ResourceLocation? {
        val value = text?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val full = if (value.contains(':')) value else "${ReplayRecorder.NAMESPACE}:$value"
        val withFolder = if (full.substringAfter(':').startsWith("${SmeReplay.FOLDER}/")) full else "${full.substringBefore(':')}:${SmeReplay.FOLDER}/${full.substringAfter(':')}"
        val withExtension = if (SmeReplay.isReplayPath(withFolder)) withFolder else "$withFolder.${SmeReplay.EXTENSION}"
        return ResourceLocation.tryParse(withExtension)
    }

    fun ids(): List<ResourceLocation> = try {
        Minecraft.getInstance().resourceManager
            .listResources(SmeReplay.FOLDER) { SmeReplay.isReplayPath(it.path) }
            .keys.sortedBy { it.toString() }
    } catch (e: Exception) {
        emptyList()
    }

    fun load(id: ResourceLocation): CompletableFuture<TakeModel> = loads.computeIfAbsent(id) {
        CompletableFuture.supplyAsync({ SmeReplay.decode(read(id)) }, executor).whenComplete { _, error ->
            if (error != null) {
                EngineLog.channel("Replay").warn("Дубль {} не читается: {}", id, (error.cause ?: error).message)
                loads.remove(id)
            }
        }
    }

    fun loaded(id: ResourceLocation): TakeModel? = loads[id]?.takeIf { it.isDone && !it.isCompletedExceptionally }?.join()

    fun summary(id: ResourceLocation): TakeSummary? = summaries.computeIfAbsent(id) {
        runCatching { SmeReplay.summary(read(id)) }
    }.getOrNull()

    fun summaryError(id: ResourceLocation): String? = summaries[id]?.exceptionOrNull()?.message

    private val pendingSummaries = ConcurrentHashMap.newKeySet<ResourceLocation>()

    fun peekSummary(id: ResourceLocation): TakeSummary? {
        summaries[id]?.let { return it.getOrNull() }
        if (pendingSummaries.add(id)) {
            executor.execute {
                summaries.putIfAbsent(id, runCatching { SmeReplay.summary(read(id)) })
                pendingSummaries.remove(id)
            }
        }
        return null
    }

    fun summaryFailed(id: ResourceLocation): Boolean = summaries[id]?.isFailure == true

    private fun read(id: ResourceLocation): ByteArray {
        val resource = Minecraft.getInstance().resourceManager.getResource(id).orElseThrow {
            IllegalStateException("файл $id не найден")
        }
        return resource.open().use { it.readAllBytes() }
    }

    fun invalidate(id: ResourceLocation) {
        loads.remove(id)
        summaries.remove(id)
    }

    fun invalidateAll() {
        loads.clear()
        summaries.clear()
    }
}

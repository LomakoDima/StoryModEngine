package com.dimalab.storymodengine.client.runtime

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.runtime.SmeApplyGroup
import com.dimalab.storymodengine.common.runtime.SmeChange
import com.dimalab.storymodengine.common.runtime.SmeJournalEntry
import com.dimalab.storymodengine.common.runtime.SmeJournalResult
import com.dimalab.storymodengine.common.runtime.SmeRuntime
import com.dimalab.storymodengine.common.runtime.SmeRuntimeJournal
import com.dimalab.storymodengine.common.runtime.SmeSide
import com.dimalab.storymodengine.mixin.client.runtime.ReloadableResourceManagerAccessor
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.model.geom.EntityModelSet
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer
import net.minecraft.client.resources.TextureAtlasHolder
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.resources.MultiPackResourceManager
import net.minecraft.server.packs.resources.PreparableReloadListener
import net.minecraft.server.packs.resources.ReloadableResourceManager
import net.minecraft.server.packs.resources.SimpleReloadInstance
import net.minecraft.util.Unit
import java.util.EnumSet
import java.util.concurrent.CompletableFuture

enum class SmeResourceGroup(val title: String) {
    MODELS("модели и атласы"),
    SOUNDS("звуки"),
    LANG("языки"),
    FONTS("шрифты"),
    SHADERS("шейдеры"),
}

data class SmeResourceReload(val group: SmeResourceGroup) : SmeApplyGroup {
    override val id: String get() = "reload_" + group.name.lowercase()
    override val title: String get() = "Пересборка: " + group.title

    override fun run(changes: List<SmeChange>) {
        SmeResourceReloader.request(EnumSet.of(group))
    }
}

object SmeResourceReloader {

    var running by mutableStateOf(false)
        private set

    private val queued = EnumSet.noneOf(SmeResourceGroup::class.java)
    private var inFlight = false
    private var refreshQueued = false

    fun request(groups: Set<SmeResourceGroup>) {
        if (groups.isEmpty()) return
        val minecraft = Minecraft.getInstance()
        if (!minecraft.isSameThread) {
            minecraft.execute { request(groups) }
            return
        }
        queued += groups
        if (!inFlight) start()
    }

    fun refresh() {
        val minecraft = Minecraft.getInstance()
        if (!minecraft.isSameThread) {
            minecraft.execute { refresh() }
            return
        }
        refreshQueued = true
        if (!inFlight) start()
    }

    private fun start() {
        val groups = if (queued.isEmpty()) EnumSet.noneOf(SmeResourceGroup::class.java) else EnumSet.copyOf(queued)
        queued.clear()
        refreshQueued = false
        inFlight = true
        running = true
        val started = System.nanoTime()
        val minecraft = Minecraft.getInstance()
        try {
            val manager = minecraft.resourceManager as ReloadableResourceManager
            val accessor = manager as ReloadableResourceManagerAccessor
            val repository = minecraft.resourcePackRepository
            if (!ProjectPack.selectSilently()) repository.reload()
            val fresh = MultiPackResourceManager(PackType.CLIENT_RESOURCES, repository.openAllSelected())
            val previous = accessor.`storymodengine$getResources`()
            accessor.`storymodengine$setResources`(fresh)
            runCatching { previous.close() }
            val listeners = accessor.`storymodengine$getListeners`().filter { matches(it, groups) }
            if (listeners.isEmpty()) {
                finish(groups, null, started)
                return
            }
            val instance = SimpleReloadInstance.create(
                fresh, listeners, Util.backgroundExecutor(), minecraft, CompletableFuture.completedFuture(Unit.INSTANCE), false,
            )
            instance.done().whenComplete { _, error -> minecraft.execute { finish(groups, error, started) } }
        } catch (e: Exception) {
            finish(groups, e, started)
        }
    }

    private fun finish(groups: Set<SmeResourceGroup>, error: Throwable?, started: Long) {
        val minecraft = Minecraft.getInstance()
        val millis = (System.nanoTime() - started) / 1_000_000.0
        val title = if (groups.isEmpty()) "список паков" else groups.joinToString { it.title }
        if (error == null) {
            if (SmeResourceGroup.MODELS in groups) minecraft.levelRenderer.allChanged()
            if (SmeResourceGroup.FONTS in groups) com.dimalab.storymodengine.client.ui.text.font.UiFonts.reload()
            if (SmeResourceGroup.SHADERS in groups) {
                com.dimalab.storymodengine.client.postfx.PostFxChain.reload()
                if (com.dimalab.storymodengine.client.gpu.SmeGpuCaps.computeSupported()) com.dimalab.storymodengine.client.gpu.ComputeProgram.invalidateAll()
            }
            EngineLog.channel("Runtime").info("Частичная пересборка ({}) за {} мс", title, "%.0f".format(millis))
        } else {
            EngineLog.channel("Runtime").error("Частичная пересборка ($title) не удалась", error)
            EditorNotifications.error("Пересборка не удалась", "$title — можно выполнить полную перезагрузку в панели «Рантайм»")
        }
        SmeRuntimeJournal.record(
            SmeJournalEntry(
                System.currentTimeMillis(), SmeSide.CLIENT, "пересборка: $title", "Ресурсы",
                if (error == null) SmeJournalResult.APPLIED else SmeJournalResult.FAILED, millis, error?.toString(), null,
            ),
        )
        com.dimalab.storymodengine.client.editor.assets.AssetIndex.invalidate()
        inFlight = false
        running = false
        if (queued.isNotEmpty() || refreshQueued) start()
    }

    private fun matches(listener: PreparableReloadListener, groups: Set<SmeResourceGroup>): Boolean {
        val minecraft = Minecraft.getInstance()
        val name = listener.javaClass.name
        if (SmeResourceGroup.MODELS in groups) {
            if (listener === minecraft.modelManager || listener === minecraft.itemRenderer || listener === minecraft.blockRenderer ||
                listener === minecraft.particleEngine || listener === minecraft.entityRenderDispatcher ||
                listener === minecraft.blockEntityRenderDispatcher || listener === minecraft.entityModels
            ) return true
            if (listener is BlockEntityWithoutLevelRenderer || listener is EntityModelSet || listener is TextureAtlasHolder) return true
        }
        if (SmeResourceGroup.SOUNDS in groups && listener === minecraft.soundManager) return true
        if (SmeResourceGroup.LANG in groups && listener === minecraft.languageManager) return true
        if (SmeResourceGroup.FONTS in groups && name.startsWith("net.minecraft.client.gui.font.FontManager")) return true
        if (SmeResourceGroup.SHADERS in groups && name.startsWith("net.minecraft.client.renderer.GameRenderer")) return true
        return false
    }

    fun requestFromRuntime(group: SmeResourceGroup) = SmeRuntime.defer(SmeResourceReload(group))
}

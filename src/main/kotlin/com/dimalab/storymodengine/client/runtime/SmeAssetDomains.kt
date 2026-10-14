package com.dimalab.storymodengine.client.runtime

import com.dimalab.storymodengine.api.runtime.SmeRuntimeDomain
import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.common.runtime.SmeApply
import com.dimalab.storymodengine.common.runtime.SmeChange
import com.dimalab.storymodengine.common.runtime.SmeReloadDomain
import com.dimalab.storymodengine.common.runtime.SmeRuntime
import com.dimalab.storymodengine.common.runtime.SmeSide
import net.minecraft.client.Minecraft
import net.minecraft.server.packs.PackType

private fun clientAsset(change: SmeChange): Boolean = change.packType == PackType.CLIENT_RESOURCES

object SmeAssetPaths {

    val ATLAS_TEXTURES = listOf("textures/block/", "textures/item/", "textures/particle/", "textures/painting/", "textures/mob_effect/", "textures/trims/")

    fun isAtlasTexture(path: String): Boolean = ATLAS_TEXTURES.any { path.startsWith(it) } && (path.endsWith(".png") || path.endsWith(".png.mcmeta"))

    fun isSound(path: String): Boolean = path == "sounds.json" || (path.startsWith("sounds/") && path.endsWith(".ogg"))

    fun isLang(path: String): Boolean = path.startsWith("lang/") && path.endsWith(".json")

    fun isVanillaFont(path: String): Boolean = path.startsWith("font/")

    fun isUiFont(path: String): Boolean = path.startsWith("fonts/") || path.startsWith("sme_fonts/")

    fun isVanillaModel(path: String): Boolean =
        (path.startsWith("models/") && path.endsWith(".json")) || path.startsWith("blockstates/") || path.startsWith("particles/") || path.startsWith("atlases/")

    fun isVideo(path: String): Boolean = path.startsWith("videos/") && com.dimalab.storymodengine.client.video.VideoSource.isVideoPath(path)

    fun isReplay(path: String): Boolean = path.startsWith("replays/") && path.endsWith(".smereplay")

    fun isPostFxPreset(path: String): Boolean = path.startsWith("sme_postfx/") && path.endsWith(".json")

    fun isPostShader(path: String): Boolean = path.startsWith("shaders/post/") || path.startsWith("shaders/program/")

    fun isCoreShader(path: String): Boolean = path.startsWith("shaders/core/") || path.startsWith("shaders/include/")

    fun isUiLayout(path: String): Boolean = path.startsWith("sme_layouts/") && path.endsWith(".json")

    fun isCreativeTabs(path: String): Boolean = path.startsWith("sme_creative/") && path.endsWith(".json")
}

@SmeRuntimeDomain(client = true)
object CreativeTabDomain : SmeReloadDomain {
    override val id = "creative_tabs"
    override val title = "Вкладки креатива"
    override val side = SmeSide.CLIENT

    override fun accepts(change: SmeChange) = clientAsset(change) && SmeAssetPaths.isCreativeTabs(change.id.path)

    override fun apply(change: SmeChange): SmeApply {
        com.dimalab.storymodengine.client.creative.CreativeTabs.reload(Minecraft.getInstance().resourceManager)
        AssetIndex.invalidate()
        return SmeApply.APPLIED
    }
}

@SmeRuntimeDomain(client = true)
object SoundDomain : SmeReloadDomain {
    override val id = "sound"
    override val title = "Звуки"
    override val side = SmeSide.CLIENT

    override fun accepts(change: SmeChange) = clientAsset(change) && SmeAssetPaths.isSound(change.id.path)

    override fun apply(change: SmeChange): SmeApply {
        SmeResourceReloader.requestFromRuntime(SmeResourceGroup.SOUNDS)
        AssetIndex.invalidate()
        return SmeApply.APPLIED
    }
}

@SmeRuntimeDomain(client = true)
object LangDomain : SmeReloadDomain {
    override val id = "lang"
    override val title = "Языки"
    override val side = SmeSide.CLIENT

    override fun accepts(change: SmeChange) = clientAsset(change) && SmeAssetPaths.isLang(change.id.path)

    override fun apply(change: SmeChange): SmeApply {
        SmeResourceReloader.requestFromRuntime(SmeResourceGroup.LANG)
        return SmeApply.APPLIED
    }
}

@SmeRuntimeDomain(client = true)
object FontDomain : SmeReloadDomain {
    override val id = "font"
    override val title = "Шрифты"
    override val side = SmeSide.CLIENT

    override fun accepts(change: SmeChange) =
        clientAsset(change) && (SmeAssetPaths.isVanillaFont(change.id.path) || SmeAssetPaths.isUiFont(change.id.path))

    override fun apply(change: SmeChange): SmeApply {
        if (SmeAssetPaths.isVanillaFont(change.id.path)) {
            SmeResourceReloader.requestFromRuntime(SmeResourceGroup.FONTS)
        } else {
            com.dimalab.storymodengine.client.ui.text.font.UiFonts.reload()
        }
        AssetIndex.invalidate()
        return SmeApply.APPLIED
    }
}

@SmeRuntimeDomain(client = true)
object VanillaModelDomain : SmeReloadDomain {
    override val id = "vanilla_model"
    override val title = "Модели предметов и блоков"
    override val side = SmeSide.CLIENT

    override fun accepts(change: SmeChange) = clientAsset(change) && SmeAssetPaths.isVanillaModel(change.id.path)

    override fun apply(change: SmeChange): SmeApply {
        SmeResourceReloader.requestFromRuntime(SmeResourceGroup.MODELS)
        return SmeApply.APPLIED
    }
}

@SmeRuntimeDomain(client = true)
object VideoDomain : SmeReloadDomain {
    override val id = "video"
    override val title = "Видео"
    override val side = SmeSide.CLIENT

    override fun accepts(change: SmeChange) = clientAsset(change) && SmeAssetPaths.isVideo(change.id.path)

    override fun apply(change: SmeChange): SmeApply {
        com.dimalab.storymodengine.client.video.VideoSources.invalidate()
        com.dimalab.storymodengine.client.video.VideoThumbnails.invalidate()
        AssetIndex.invalidate()
        return SmeApply.APPLIED
    }
}

@SmeRuntimeDomain(client = true)
object ReplayDomain : SmeReloadDomain {
    override val id = "replay"
    override val title = "Записи"
    override val side = SmeSide.CLIENT

    override fun accepts(change: SmeChange) = clientAsset(change) && SmeAssetPaths.isReplay(change.id.path)

    override fun apply(change: SmeChange): SmeApply {
        com.dimalab.storymodengine.client.replay.TakeLibrary.invalidate(change.id)
        AssetIndex.invalidate()
        return SmeApply.APPLIED
    }
}

@SmeRuntimeDomain(client = true)
object PostFxDomain : SmeReloadDomain {
    override val id = "postfx"
    override val title = "Постобработка и шейдеры"
    override val side = SmeSide.CLIENT

    override fun accepts(change: SmeChange): Boolean {
        if (!clientAsset(change)) return false
        val path = change.id.path
        return SmeAssetPaths.isPostFxPreset(path) || SmeAssetPaths.isPostShader(path) || SmeAssetPaths.isCoreShader(path)
    }

    override fun apply(change: SmeChange): SmeApply {
        val path = change.id.path
        when {
            SmeAssetPaths.isPostFxPreset(path) -> com.dimalab.storymodengine.client.postfx.PostFxPresets.rescan()
            SmeAssetPaths.isPostShader(path) -> {
                com.dimalab.storymodengine.client.postfx.PostFxDiscovery.rescan()
                com.dimalab.storymodengine.client.postfx.PostFxChain.reload()
            }
            else -> SmeResourceReloader.requestFromRuntime(SmeResourceGroup.SHADERS)
        }
        return SmeApply.APPLIED
    }
}

@SmeRuntimeDomain(client = true)
object UiLayoutDomain : SmeReloadDomain {
    override val id = "ui_layout"
    override val title = "Макеты UI"
    override val side = SmeSide.CLIENT

    override fun accepts(change: SmeChange) = clientAsset(change) && SmeAssetPaths.isUiLayout(change.id.path)

    override fun apply(change: SmeChange): SmeApply {
        com.dimalab.storymodengine.client.uidesigner.model.UiLayouts.reload(Minecraft.getInstance().resourceManager)
        return SmeApply.APPLIED
    }
}

object ClientAssetFallback : SmeReloadDomain {
    override val id = "asset_index"
    override val title = "Индекс ассетов"
    override val side = SmeSide.CLIENT

    override fun accepts(change: SmeChange) = clientAsset(change)

    override fun apply(change: SmeChange): SmeApply {
        AssetIndex.invalidate()
        return SmeApply.APPLIED
    }

    fun install() = SmeRuntime.fallback(this)
}

package com.dimalab.storymodengine.client.runtime

import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.client.editor.prefab.Prefabs
import com.dimalab.storymodengine.client.model.ModelTextureLoader
import com.dimalab.storymodengine.client.vfx.compile.VfxRegistry
import com.dimalab.storymodengine.client.vfx.definition.VfxJson
import com.dimalab.storymodengine.client.vfx.format.SmeVfx
import com.dimalab.storymodengine.client.vfx.format.VfxEmbeddedTextures
import com.dimalab.storymodengine.common.model.ModelRegistry
import com.dimalab.storymodengine.common.runtime.SmeApply
import com.dimalab.storymodengine.common.runtime.SmeChange
import com.dimalab.storymodengine.common.runtime.SmeReloadDomain
import com.dimalab.storymodengine.common.runtime.SmeRuntime
import com.dimalab.storymodengine.common.runtime.SmeSide
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.PackType

@com.dimalab.storymodengine.api.runtime.SmeRuntimeDomain(client = true)
object VfxDomain : SmeReloadDomain {

    override val id = "vfx"
    override val title = "VFX"
    override val side = SmeSide.CLIENT

    override fun accepts(change: SmeChange): Boolean =
        change.packType == PackType.CLIENT_RESOURCES &&
            change.id.path.startsWith("sme_vfx/") &&
            (change.id.path.endsWith(".json") || change.id.path.endsWith(".${SmeVfx.EXTENSION}"))

    override fun apply(change: SmeChange): SmeApply {
        val effectId = ResourceLocation.tryParse(
            change.id.namespace + ":" + change.id.path.removePrefix("sme_vfx/").removeSuffix(".json").removeSuffix(".${SmeVfx.EXTENSION}"),
        ) ?: return SmeApply.FAILED
        if (change.deleted) {
            VfxRegistry.unregister(effectId)
            AssetIndex.invalidate()
            return SmeApply.APPLIED
        }
        val bytes = readBytes(change) ?: return SmeRuntime.fail("файл не читается")
        val root = if (SmeVfx.isContainer(bytes)) {
            val file = SmeVfx.decode(bytes)
            VfxEmbeddedTextures.put(file.textures)
            file.root
        } else {
            JsonParser.parseString(String(bytes, Charsets.UTF_8)).asJsonObject
        }
        VfxRegistry.register(VfxJson.parse(effectId, root))?.let { return SmeRuntime.fail(it) }
        return SmeApply.APPLIED
    }
}

@com.dimalab.storymodengine.api.runtime.SmeRuntimeDomain(client = true)
object PrefabDomain : SmeReloadDomain {

    override val id = "prefab"
    override val title = "Префабы"
    override val side = SmeSide.CLIENT

    override fun accepts(change: SmeChange): Boolean =
        change.packType == PackType.CLIENT_RESOURCES && change.id.path.startsWith("sme_prefabs/") && change.id.path.endsWith(".json")

    override fun apply(change: SmeChange): SmeApply {
        Prefabs.invalidate()
        AssetIndex.invalidate()
        return SmeApply.APPLIED
    }
}

@com.dimalab.storymodengine.api.runtime.SmeRuntimeDomain(client = true)
object TextureDomain : SmeReloadDomain {

    override val id = "texture"
    override val title = "Текстуры"
    override val side = SmeSide.CLIENT

    override fun accepts(change: SmeChange): Boolean =
        change.packType == PackType.CLIENT_RESOURCES && (change.id.path.endsWith(".png") || change.id.path.endsWith(".png.mcmeta"))

    override fun apply(change: SmeChange): SmeApply {
        val minecraft = Minecraft.getInstance()
        val textureId = net.minecraft.resources.ResourceLocation(change.id.namespace, change.id.path.removeSuffix(".mcmeta"))
        minecraft.textureManager.release(textureId)
        if (SmeAssetPaths.isAtlasTexture(change.id.path)) SmeResourceReloader.requestFromRuntime(SmeResourceGroup.MODELS)
        ModelTextureLoader.releaseAll()
        VfxRegistry.refreshAtlas()
        AssetIndex.invalidate()
        return SmeApply.APPLIED
    }
}

@com.dimalab.storymodengine.api.runtime.SmeRuntimeDomain(client = true)
object ModelDomain : SmeReloadDomain {

    override val id = "model"
    override val title = "Модели"
    override val side = SmeSide.CLIENT

    private val meta = com.dimalab.storymodengine.common.model.ModelMetadata.EXTENSION

    override fun accepts(change: SmeChange): Boolean =
        change.packType == PackType.CLIENT_RESOURCES &&
            change.id.path.startsWith("storymodengine/models/") &&
            (change.id.path.endsWith(".gltf") || change.id.path.endsWith(".glb") || change.id.path.endsWith(meta))

    override fun apply(change: SmeChange): SmeApply {
        val path = change.id.path.removeSuffix(meta)
        val modelId = ResourceLocation.tryParse(
            change.id.namespace + ":" + path.removePrefix("storymodengine/models/").substringBeforeLast('.'),
        ) ?: return SmeApply.FAILED
        ModelRegistry.forget(modelId)
        AssetIndex.invalidate()
        return SmeApply.APPLIED
    }
}

@com.dimalab.storymodengine.api.runtime.SmeRuntimeDomain(client = true)
object AnimationLibraryDomain : SmeReloadDomain {

    override val id = "animation"
    override val title = "Анимации"
    override val side = SmeSide.CLIENT

    override fun accepts(change: SmeChange): Boolean =
        change.packType == PackType.CLIENT_RESOURCES &&
            change.id.path.startsWith(com.dimalab.storymodengine.common.model.anim.AnimationLibrary.DIRECTORY) &&
            change.id.path.endsWith(com.dimalab.storymodengine.common.model.anim.AnimationLibrary.EXTENSION)

    override fun apply(change: SmeChange): SmeApply {
        val libraryId = ResourceLocation.tryParse(
            change.id.namespace + ":" + change.id.path
                .removePrefix(com.dimalab.storymodengine.common.model.anim.AnimationLibrary.DIRECTORY)
                .removeSuffix(com.dimalab.storymodengine.common.model.anim.AnimationLibrary.EXTENSION),
        ) ?: return SmeApply.FAILED
        val affected = ModelRegistry.all().filter { libraryId in it.metadata().animationLibraries() }.map { it.id() }
        for (id in affected) ModelRegistry.forget(id)
        AssetIndex.invalidate()
        return SmeApply.APPLIED
    }
}

private fun readBytes(change: SmeChange): ByteArray? {
    change.path?.let { path ->
        return try {
            java.nio.file.Files.readAllBytes(path)
        } catch (e: Exception) {
            null
        }
    }
    val resource = Minecraft.getInstance().resourceManager.getResource(change.id).orElse(null) ?: return null
    return try {
        resource.open().use { it.readAllBytes() }
    } catch (e: Exception) {
        null
    }
}

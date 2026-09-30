package com.dimalab.storymodengine.client.postfx

import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.mixin.client.PostChainAccessor
import com.mojang.blaze3d.pipeline.RenderTarget
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.PostChain
import net.minecraft.resources.ResourceLocation

class PostFxChain private constructor(val id: ResourceLocation, private val chain: PostChain) {

    private var width = 0
    private var height = 0

    fun fit(target: RenderTarget) {
        if (target.width == width && target.height == height) return
        width = target.width
        height = target.height
        chain.resize(width, height)
    }

    fun setUniform(name: String, values: FloatArray) {
        @Suppress("CAST_NEVER_SUCCEEDS")
        val passes = (chain as PostChainAccessor).`sme$passes`()
        for (pass in passes) {
            val uniform = pass.effect.safeGetUniform(name)
            when (values.size) {
                1 -> uniform.set(values[0])
                2 -> uniform.set(values[0], values[1])
                3 -> uniform.set(values[0], values[1], values[2])
                4 -> uniform.set(values[0], values[1], values[2], values[3])
            }
        }
    }

    fun process(partialTick: Float) {
        chain.process(partialTick)
    }

    fun close() {
        chain.close()
    }

    companion object {

        private val cache = HashMap<String, PostFxChain>()
        private val broken = HashSet<ResourceLocation>()

        fun isBroken(id: ResourceLocation): Boolean = id in broken

        fun acquire(id: ResourceLocation, target: RenderTarget): PostFxChain? {
            if (id in broken) return null
            val key = id.toString() + "|" + System.identityHashCode(target)
            cache[key]?.let {
                it.fit(target)
                return it
            }
            val minecraft = Minecraft.getInstance()
            val created = try {
                PostChain(minecraft.textureManager, minecraft.resourceManager, target, id)
            } catch (e: Exception) {
                broken += id
                EngineLog.channel("PostFx").warn("Цепочка {} не собралась, эффект уходит на запасной путь: {}", id, e.toString())
                return null
            }
            val wrapper = PostFxChain(id, created)
            wrapper.fit(target)
            cache[key] = wrapper
            return wrapper
        }

        fun releaseFor(target: RenderTarget) {
            val suffix = "|" + System.identityHashCode(target)
            val keys = cache.keys.filter { it.endsWith(suffix) }
            for (key in keys) {
                runCatching { cache.remove(key)?.close() }
            }
        }

        fun release() {
            for (chain in cache.values) {
                runCatching { chain.close() }
            }
            cache.clear()
        }

        fun reload() {
            release()
            broken.clear()
        }
    }
}

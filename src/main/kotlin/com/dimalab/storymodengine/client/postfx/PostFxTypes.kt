package com.dimalab.storymodengine.client.postfx

enum class PostFxMode { WORLD_PASS, AFTER_COMPOSITE, DISABLED }

enum class PostFxParamType { FLOAT, COLOR, VEC2 }

class PostFxParam(
    val key: String,
    val uniform: String,
    val label: String,
    val type: PostFxParamType,
    val default: FloatArray,
    val min: Float = 0f,
    val max: Float = 1f,
)

enum class PostFxFallbackKind { NONE, FILL, VIGNETTE, FLASH }

class PostFxEffect(
    val id: String,
    val title: String,
    val shader: String?,
    val chain: net.minecraft.resources.ResourceLocation?,
    val params: List<PostFxParam>,
    val fallback: PostFxFallbackKind = PostFxFallbackKind.NONE,
    val builtin: Boolean = true,
) {
    fun param(key: String): PostFxParam? = params.firstOrNull { it.key == key }
}

class PostFxRequest(
    val effect: String,
    val strength: Float,
    val params: Map<String, FloatArray>,
    val priority: Int = 0,
    val color: Int = -16777216,
    val hideHud: Boolean? = null,
)

package com.dimalab.storymodengine.client.postfx

import com.dimalab.storymodengine.common.StoryModEngine
import net.minecraft.resources.ResourceLocation

object PostFxRegistry {

    private fun float(key: String, uniform: String, label: String, value: Float, min: Float, max: Float) =
        PostFxParam(key, uniform, label, PostFxParamType.FLOAT, floatArrayOf(value), min, max)

    private fun color(key: String, uniform: String, label: String, r: Float, g: Float, b: Float, a: Float) =
        PostFxParam(key, uniform, label, PostFxParamType.COLOR, floatArrayOf(r, g, b, a))

    private fun vec2(key: String, uniform: String, label: String, x: Float, y: Float) =
        PostFxParam(key, uniform, label, PostFxParamType.VEC2, floatArrayOf(x, y))

    private fun chain(name: String) = ResourceLocation(StoryModEngine.MODID, "shaders/post/$name.json")


    val FILL = PostFxEffect(
        "fill", "Заливка", "fill", null,
        listOf(color("color", "SmeColor", "Цвет", 0f, 0f, 0f, 1f)),
        PostFxFallbackKind.FILL,
    )

    val VIGNETTE = PostFxEffect(
        "vignette", "Виньетка", "vignette", null,
        listOf(
            color("color", "SmeColor", "Цвет", 0f, 0f, 0f, 1f),
            float("softness", "SmeSoftness", "Мягкость", 0.45f, 0.01f, 1f),
            float("roundness", "SmeRoundness", "Округлость", 1f, 0f, 1f),
        ),
        PostFxFallbackKind.VIGNETTE,
    )

    val FLASH = PostFxEffect(
        "flash", "Вспышка", "flash", null,
        listOf(color("color", "SmeColor", "Цвет", 1f, 1f, 1f, 1f)),
        PostFxFallbackKind.FLASH,
    )

    val BLUR = PostFxEffect(
        "blur", "Размытие", "blur", null,
        listOf(float("radius", "SmeRadius", "Радиус, пикс.", 6f, 1f, 12f)),
    )

    val CHROMATIC = PostFxEffect(
        "chromatic", "Хроматическая аберрация", "chromatic", null,
        listOf(
            float("amount", "SmeAmount", "Разведение каналов", 1f, 0f, 8f),
            vec2("center", "SmeCenter", "Центр", 0.5f, 0.5f),
        ),
    )

    val GRADE = PostFxEffect(
        "color_grade", "Цветокоррекция", "grade", null,
        listOf(
            float("exposure", "SmeExposure", "Экспозиция", 1f, 0f, 4f),
            float("contrast", "SmeContrast", "Контраст", 1f, 0f, 4f),
            float("saturation", "SmeSaturation", "Насыщенность", 1f, 0f, 4f),
            color("tint", "SmeTint", "Тонировка", 1f, 1f, 1f, 0f),
        ),
    )

    val DISTORT = PostFxEffect(
        "distort", "Искажение", "distort", null,
        listOf(
            float("amplitude", "SmeAmplitude", "Амплитуда", 1f, 0f, 20f),
            float("frequency", "SmeFrequency", "Частота", 3f, 0f, 20f),
            float("speed", "SmeSpeed", "Скорость", 2f, 0f, 20f),
        ),
    )

    val RADIAL = PostFxEffect(
        "radial_blur", "Радиальное размытие", "radial", null,
        listOf(
            float("amount", "SmeAmount", "Сила", 1f, 0f, 8f),
            vec2("center", "SmeCenter", "Центр", 0.5f, 0.5f),
        ),
    )

    val GLITCH = PostFxEffect(
        "glitch", "Глитч", "glitch", null,
        listOf(
            float("amount", "SmeAmount", "Сила сбоя", 1f, 0f, 4f),
            float("blocks", "SmeBlocks", "Строк", 24f, 2f, 200f),
        ),
    )

    val TINT = PostFxEffect(
        "tint", "Тонирование", "tint", null,
        listOf(
            color("color", "SmeColor", "Цвет", 1f, 0.87f, 0.62f, 1f),
            float("saturation", "SmeSaturation", "Насыщенность", 0f, 0f, 1f),
        ),
    )

    val GRAIN = PostFxEffect(
        "grain", "Зерно плёнки", "grain", null,
        listOf(float("amount", "SmeAmount", "Сила", 1f, 0f, 4f)),
    )

    val SCANLINES = PostFxEffect(
        "scanlines", "Строчная развёртка", "scanlines", null,
        listOf(
            float("amount", "SmeAmount", "Глубина", 0.6f, 0f, 1f),
            float("count", "SmeCount", "Строк", 300f, 10f, 1200f),
        ),
    )

    val PIXELATE = PostFxEffect(
        "pixelate", "Пикселизация", "pixelate", null,
        listOf(float("amount", "SmeAmount", "Блоков по ширине", 96f, 8f, 480f)),
    )

    val INVERT = PostFxEffect(
        "invert", "Инверсия", "invert", null,
        emptyList(),
    )

    val LETTERBOX = PostFxEffect(
        "letterbox", "Киношные полосы", "letterbox", null,
        listOf(
            float("amount", "SmeAmount", "Высота полос", 0.12f, 0f, 0.5f),
            color("color", "SmeColor", "Цвет полос", 0f, 0f, 0f, 1f),
        ),
    )

    val DEPTH_OF_FIELD = PostFxEffect(
        "depth_of_field", "Фокус (глубина резкости)", "dof", null,
        listOf(
            float("focus", "SmeFocus", "Дистанция фокуса, блоков", 8f, 0.1f, 256f),
            float("range", "SmeRange", "Зона резкости, блоков", 1.5f, 0f, 64f),
            float("radius", "SmeRadius", "Сила размытия, пикс.", 16f, 1f, 32f),
            float("auto", "SmeAuto", "Автофокус (0 — выкл, 1 — вкл)", 0f, 0f, 1f),
            float("speed", "SmeSpeed", "Скорость автофокуса", 5f, 0.5f, 20f),
        ),
    )

    private val builtins = listOf(
        FILL, VIGNETTE, FLASH, BLUR, CHROMATIC, GRADE, DISTORT, RADIAL,
        GLITCH, TINT, GRAIN, SCANLINES, PIXELATE, INVERT, LETTERBOX, DEPTH_OF_FIELD,
    )

    private val discovered = LinkedHashMap<String, PostFxEffect>()

    fun all(): List<PostFxEffect> = builtins + discovered.values

    fun builtinChains(): Set<ResourceLocation> = builtins.mapNotNull { it.chain }.toSet()

    fun of(id: String): PostFxEffect? = builtins.firstOrNull { it.id == id } ?: discovered[id]

    fun titleOf(id: String): String = of(id)?.title ?: id

    fun legacyMode(mode: String?): PostFxEffect = when (mode?.lowercase()) {
        "fill" -> FILL
        "flash" -> FLASH
        else -> VIGNETTE
    }

    fun replaceDiscovered(effects: List<PostFxEffect>) {
        discovered.clear()
        for (effect in effects) discovered[effect.id] = effect
    }
}

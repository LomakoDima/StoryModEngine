package com.dimalab.storymodengine.client.postfx

import com.dimalab.storymodengine.client.model.IrisCompat
import com.dimalab.storymodengine.common.logging.EngineLog
import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.systems.RenderSystem
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL14

object PostFxCapabilities {

    var enabled = true

    var forced: PostFxMode? = null

    var passthrough = false

    var hideHud = true

    fun mode(): PostFxMode {
        if (!enabled) return PostFxMode.DISABLED
        forced?.let { return it }
        return PostFxMode.AFTER_COMPOSITE
    }

    fun shaderPack(): Boolean = IrisCompat.isShaderPackActive()
}

object PostFxStack {

    const val MAX_ACTIVE = 6

    private val producers = ArrayList<Runnable>()
    private val requests = ArrayList<PostFxRequest>()
    private val fallbacks = ArrayList<PostFxRequest>()
    private val announced = HashSet<String>()
    private var lastReport = emptyList<String>()
    private var lastApplied = 0
    private var probe = true
    private var time = 0f
    private var lastNanos = 0L

    fun addProducer(producer: Runnable) {
        producers += producer
    }

    fun collect() {
        beginFrame()
        for (producer in producers) producer.run()
        updateHud(requests.any { it.hideHud ?: PostFxCapabilities.hideHud })
        dedupe()
    }

    private const val HUD_OWNER = "sme_postfx"

    var hudHidden = false
        private set

    private fun updateHud(hide: Boolean) {
        if (hide == hudHidden) return
        hudHidden = hide
        if (hide) {
            com.dimalab.storymodengine.client.ui.hud.HudSuppression.hideAllExcept(HUD_OWNER, emptyList())
        } else {
            com.dimalab.storymodengine.client.ui.hud.HudSuppression.release(HUD_OWNER)
        }
    }

    private fun beginFrame() {
        requests.clear()
        fallbacks.clear()
        val now = System.nanoTime()
        if (lastNanos != 0L) {
            time += ((now - lastNanos) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.1f)
        }
        lastNanos = now
    }

    private fun dedupe() {
        if (requests.size < 2) return
        val strongest = LinkedHashMap<String, PostFxRequest>()
        for (request in requests) {
            val current = strongest[request.effect]
            if (current == null || request.strength > current.strength) strongest[request.effect] = request
        }
        if (strongest.size == requests.size) return
        requests.clear()
        requests += strongest.values
    }

    fun request(request: PostFxRequest) {
        if (request.strength <= 0.002f) return
        requests += request
    }

    fun pendingFallbacks(): List<PostFxRequest> = fallbacks

    fun hasWork(): Boolean = requests.isNotEmpty()

    fun status(): List<String> {
        val lines = ArrayList<String>()
        lines += "Постобработка: " + if (PostFxCapabilities.enabled) "включена" else "выключена"
        lines += "Режим: " + PostFxCapabilities.mode() +
            (if (PostFxCapabilities.forced != null) " (задан вручную)" else " (авто)") +
            ", пакет шейдеров: " + if (PostFxCapabilities.shaderPack()) "да" else "нет"
        if (PostFxCapabilities.passthrough) lines += "Холостой прогон: сила принудительно 0"
        lines += "Интерфейс игры во время эффектов: " + (if (PostFxCapabilities.hideHud) "скрывается" else "показывается") +
            (if (hudHidden) " · сейчас скрыт" else "")
        lines += "Применено в последнем кадре: $lastApplied"
        if (lastReport.isEmpty()) lines += "Запросов не было" else lines += lastReport
        return lines
    }

    fun runOn(target: RenderTarget, partialTick: Float) {
        if (requests.isEmpty()) {
            lastReport = emptyList()
            lastApplied = 0
            return
        }
        execute(target, partialTick, requests, fallbacks)
        restore(target)
    }

    fun runIsolated(target: RenderTarget, partialTick: Float, pending: List<PostFxRequest>) {
        if (pending.isEmpty()) return
        execute(target, partialTick, pending, null)
        RenderSystem.colorMask(true, true, true, true)
        RenderSystem.depthMask(true)
        restoreState()
        if (scissorWasOn) {
            GlStateManager._enableScissorTest()
            GlStateManager._scissorBox(scissorBox[0], scissorBox[1], scissorBox[2], scissorBox[3])
            scissorWasOn = false
        }
    }

    private fun execute(
        target: RenderTarget,
        partialTick: Float,
        pending: List<PostFxRequest>,
        missed: MutableList<PostFxRequest>?,
    ) {
        prepare()
        val ordered = pending.sortedByDescending { it.priority }
        val report = ArrayList<String>(ordered.size)
        var used = 0
        for (request in ordered) {
            val effect = PostFxRegistry.of(request.effect)
            if (effect == null) {
                report += describe(request, "эффект не найден в реестре")
                continue
            }
            if (used >= MAX_ACTIVE) {
                report += describe(request, "пропущен, предел ${MAX_ACTIVE} проходов за кадр")
                continue
            }
            val strength = if (PostFxCapabilities.passthrough) 0f else request.strength.coerceIn(0f, 1f)
            if (effect.id == LensFocus.EFFECT) {
                val problem = runDepthOfField(effect, request, target, strength)
                if (problem != null) {
                    report += describe(request, problem)
                    continue
                }
                used++
                report += describe(request, if (PostFxCapabilities.passthrough) "применён вхолостую (сила 0)" else "применён")
                continue
            }
            if (effect.shader != null) {
                if (!runBuiltin(effect, request, target, strength)) {
                    if (missed != null && effect.fallback != PostFxFallbackKind.NONE) missed += request
                    report += describe(request, "шейдер не загружен")
                    continue
                }
            } else {
                val chain = PostFxChain.acquire(effect.chain ?: continue, target)
                if (chain == null) {
                    if (missed != null && effect.fallback != PostFxFallbackKind.NONE) missed += request
                    report += describe(request, "цепочка не собралась")
                    continue
                }
                chain.setUniform("Strength", floatArrayOf(strength))
                chain.setUniform("FxTime", floatArrayOf(time))
                for (param in effect.params) {
                    val raw = request.params[param.key] ?: param.default
                    val value = if (raw.size > param.default.size) raw.copyOf(param.default.size) else raw
                    chain.setUniform(param.uniform, value)
                }
                chain.process(partialTick)
            }
            used++
            report += describe(request, if (PostFxCapabilities.passthrough) "применён вхолостую (сила 0)" else "применён")
        }
        if (missed != null) {
            lastReport = report
            lastApplied = used
            for (line in report) {
                if (announced.add(line.substringBefore(" сила") + " — " + line.substringAfterLast(" — "))) {
                    EngineLog.channel("PostFx").info(line)
                }
            }
        }
    }

    private fun runBuiltin(
        effect: PostFxEffect,
        request: PostFxRequest,
        target: RenderTarget,
        strength: Float,
    ): Boolean {
        val size = PostFxPass.sizeOf(target)
        if (probe) {
            probe = false
            val before = PostFxPass.samplePixels(target)
            val copy = PostFxPass.capture(target)
            val after = if (copy == null) "копия не создана" else PostFxPass.samplePixels(copy)
            EngineLog.channel("PostFx").info(
                "Замер кадра: главный буфер {}x{} id {} -> {}; копия -> {}",
                target.width, target.height, target.frameBufferId, before, after,
            )
        }
        if (effect.id == "blur") {
            val blur = PostFxShaders.get("blur") ?: return false
            val mix = PostFxShaders.get("blur_mix") ?: return false
            val source = PostFxPass.capture(target) ?: return false
            val middle = PostFxPass.scratch() ?: return false
            val radius = (request.params["radius"] ?: effect.param("radius")?.default ?: floatArrayOf(6f))[0]
            PostFxPass.draw(blur, middle, source.colorTextureId) { shader ->
                shader.getUniform("SmeDir")?.set(1f, 0f)
                shader.getUniform("SmeRadius")?.set(radius)
                shader.getUniform("SmeSize")?.set(size[0], size[1])
            }
            PostFxPass.draw(mix, target, middle.colorTextureId, source.colorTextureId) { shader ->
                shader.getUniform("SmeDir")?.set(0f, 1f)
                shader.getUniform("SmeRadius")?.set(radius)
                shader.getUniform("SmeSize")?.set(size[0], size[1])
                shader.getUniform("SmeStrength")?.set(strength)
            }
            return true
        }
        val shader = PostFxShaders.get(effect.shader ?: return false) ?: return false
        val source = PostFxPass.capture(target) ?: return false
        PostFxPass.draw(shader, target, source.colorTextureId) { instance ->
            instance.getUniform("SmeStrength")?.set(strength)
            instance.getUniform("SmeTime")?.set(time)
            instance.getUniform("SmeSize")?.set(size[0], size[1])
            for (param in effect.params) {
                val raw = request.params[param.key] ?: param.default
                val uniform = instance.getUniform(param.uniform) ?: continue
                when (param.default.size) {
                    1 -> uniform.set(raw[0])
                    2 -> uniform.set(raw[0], raw[1])
                    3 -> uniform.set(raw[0], raw[1], raw[2])
                    4 -> uniform.set(raw[0], raw[1], raw[2], raw[3])
                }
            }
        }
        return true
    }

    var lastFocus = 0f
        private set

    private fun runDepthOfField(effect: PostFxEffect, request: PostFxRequest, target: RenderTarget, strength: Float): String? {
        DepthCapture.demand()
        val depth = DepthCapture.texture(target.width, target.height) ?: return "нет кадра глубины (ждём следующий кадр)"
        val shader = PostFxShaders.get("dof") ?: return "шейдер не загружен"
        fun value(key: String): Float = (request.params[key] ?: effect.param(key)?.default ?: floatArrayOf(0f))[0]
        val focus = if (value("auto") >= 0.5f) AutoFocus.distance(value("speed")) else value("focus")
        lastFocus = focus.coerceAtLeast(0.1f)
        val radius = value("radius") * strength * (target.height / 1080f).coerceAtLeast(0.5f)
        if (radius < 0.5f) return null
        if (focusMode == FocusDebug.NO_DRAW) return "проход пропущен (режим отладки nodraw)"
        val source = PostFxPass.capture(target) ?: return "копия кадра не создана"
        val size = PostFxPass.sizeOf(target)
        if (dofProbeDelay > 0) dofProbeDelay--
        val measure = dofProbe && dofProbeDelay == 0
        val before = if (measure) PostFxPass.samplePixels(target) else ""
        val copy = if (measure) PostFxPass.samplePixels(source) else ""
        val errorBefore = if (measure) GL11.glGetError() else 0
        PostFxPass.draw(shader, target, source.colorTextureId, depth) { instance ->
            instance.getUniform("SmeSize")?.set(size[0], size[1])
            instance.getUniform("SmeFocus")?.set(lastFocus)
            instance.getUniform("SmeRange")?.set(value("range").coerceAtLeast(0f))
            instance.getUniform("SmeRadius")?.set(radius.coerceAtMost(48f))
        }
        if (measure) {
            dofProbe = false
            DepthCapture.probeNextWorld()
            guiProbe = true
            val errorAfter = GL11.glGetError()
            EngineLog.channel("PostFx").info(
                "Замер фокуса: кадр до {} ; копия {} ; после {} ; расстояния {} ; фокус {} зона {} радиус {} размер {}x{} ; текстуры копия {} глубина {} ; GL ошибки до {} после {}",
                before, copy, PostFxPass.samplePixels(target), DepthCapture.sampleNow(), lastFocus, value("range"), radius,
                size[0], size[1], source.colorTextureId, depth, errorBefore, errorAfter,
            )
        }
        return null
    }

    private var dofProbe = true
    private var dofProbeDelay = 20

    var focusMode = FocusDebug.NORMAL

    private var guiProbe = false

    fun probeAfterGui(stage: String) {
        if (!guiProbe) return
        if (stage == "конец кадра") guiProbe = false
        val target = net.minecraft.client.Minecraft.getInstance().mainRenderTarget
        EngineLog.channel("PostFx").info(
            "Замер фокуса, {}: {} ; смешивание {}, функция src {} dst {}, слоты текстур {} {} {}",
            stage, PostFxPass.samplePixels(target), GL11.glIsEnabled(GL11.GL_BLEND),
            GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB),
            RenderSystem.getShaderTexture(0), RenderSystem.getShaderTexture(1), RenderSystem.getShaderTexture(2),
        )
    }

    fun rearmFocusProbe() {
        dofProbe = true
        dofProbeDelay = 20
    }

    private fun describe(request: PostFxRequest, outcome: String): String {
        val params = request.params.entries.joinToString(", ") { (key, value) ->
            key + "=" + value.joinToString("/") { String.format("%.2f", it) }
        }
        return "Эффект ${request.effect} сила ${String.format("%.3f", request.strength)}" +
            (if (params.isEmpty()) "" else " [$params]") + " — $outcome"
    }

    fun fallbackAll() {
        for (request in requests) {
            val effect = PostFxRegistry.of(request.effect) ?: continue
            if (effect.fallback != PostFxFallbackKind.NONE) fallbacks += request
        }
        requests.clear()
    }

    private val scissorBox = IntArray(4)
    private var scissorWasOn = false

    private val savedProjection = org.joml.Matrix4f()
    private var savedSorting: com.mojang.blaze3d.vertex.VertexSorting? = null
    private var depthWasOn = false

    private val guard = GlStateGuard()

    private fun saveState() {
        guard.save()
        savedProjection.set(RenderSystem.getProjectionMatrix())
        savedSorting = RenderSystem.getVertexSorting()
        depthWasOn = GL11.glIsEnabled(GL11.GL_DEPTH_TEST)
    }

    private fun restoreState() {
        RenderSystem.setProjectionMatrix(org.joml.Matrix4f(savedProjection), savedSorting ?: com.mojang.blaze3d.vertex.VertexSorting.ORTHOGRAPHIC_Z)
        if (depthWasOn) RenderSystem.enableDepthTest() else RenderSystem.disableDepthTest()
        guard.restore()
    }

    private fun prepare() {
        saveState()
        scissorWasOn = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)
        if (scissorWasOn) {
            GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, scissorBox)
            GlStateManager._disableScissorTest()
        }
        RenderSystem.disableBlend()
        RenderSystem.disableDepthTest()
        RenderSystem.resetTextureMatrix()
        RenderSystem.colorMask(true, true, true, true)
        RenderSystem.depthMask(true)
    }

    private fun restore(target: RenderTarget) {
        RenderSystem.colorMask(true, true, true, true)
        RenderSystem.depthMask(true)
        if (scissorWasOn) {
            GlStateManager._enableScissorTest()
            GlStateManager._scissorBox(scissorBox[0], scissorBox[1], scissorBox[2], scissorBox[3])
            scissorWasOn = false
        }
        target.bindWrite(true)
        RenderSystem.viewport(0, 0, target.width, target.height)
        restoreState()
    }
}

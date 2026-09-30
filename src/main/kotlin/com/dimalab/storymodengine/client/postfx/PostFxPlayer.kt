package com.dimalab.storymodengine.client.postfx

class PostFxPlay(
    val handle: Int,
    val preset: PostFxPreset,
    val duration: Float,
    val scale: Float,
) {
    var time = 0f
    var stopping = false
    var release = 0f

    val progress: Float get() = if (duration <= 0f) 0f else (time / duration).coerceIn(0f, 1f)

    val finished: Boolean
        get() = when {
            stopping -> release <= 0f
            duration <= 0f -> false
            preset.loop -> false
            else -> time >= duration
        }
}

object PostFxPlayer {

    private const val RELEASE_SECONDS = 0.35f

    private val active = ArrayList<PostFxPlay>()
    private var nextHandle = 1
    private var installed = false
    private var lastNanos = 0L

    fun install() {
        if (installed) return
        installed = true
        PostFxStack.addProducer(Runnable { emit() })
    }

    fun play(id: String, seconds: Float = -1f, strength: Float = 1f): Int {
        install()
        val preset = PostFxPresets.of(id) ?: return 0
        val duration = if (seconds >= 0f) seconds else preset.duration
        stop(id)
        val play = PostFxPlay(nextHandle++, preset, duration, strength.coerceIn(0f, 1f))
        active += play
        return play.handle
    }

    fun stop(handle: Int) {
        active.firstOrNull { it.handle == handle }?.let { beginRelease(it) }
    }

    fun stop(id: String) {
        val preset = PostFxPresets.of(id) ?: return
        for (play in active) if (play.preset.id == preset.id) beginRelease(play)
    }

    fun stopAll() {
        for (play in active) beginRelease(play)
    }

    fun clear() {
        active.clear()
    }

    fun playing(): List<PostFxPlay> = active

    fun isPlaying(id: String): Boolean {
        val preset = PostFxPresets.of(id) ?: return false
        return active.any { it.preset.id == preset.id && !it.stopping }
    }

    private fun beginRelease(play: PostFxPlay) {
        if (play.stopping) return
        play.stopping = true
        play.release = RELEASE_SECONDS
    }

    private fun emit() {
        if (active.isEmpty()) return
        val now = System.nanoTime()
        val delta = if (lastNanos == 0L) 0f else ((now - lastNanos) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.1f)
        lastNanos = now

        val iterator = active.iterator()
        while (iterator.hasNext()) {
            val play = iterator.next()
            play.time += delta
            if (play.stopping) play.release -= delta
            if (play.preset.loop && play.duration > 0f && play.time > play.duration) {
                play.time -= play.duration
            }
            if (play.finished) {
                iterator.remove()
                continue
            }
            val envelope = if (play.stopping) (play.release / RELEASE_SECONDS).coerceIn(0f, 1f) else 1f
            for (layer in play.preset.layers) {
                val curve = layer.curve.at(if (play.duration > 0f) play.progress else 0f)
                val strength = layer.strength * curve * envelope * play.scale
                if (strength <= 0.002f) continue
                PostFxStack.request(
                    PostFxRequest(layer.effect, strength, layer.params, layer.priority, hideHud = play.preset.hideHud),
                )
            }
        }
    }
}

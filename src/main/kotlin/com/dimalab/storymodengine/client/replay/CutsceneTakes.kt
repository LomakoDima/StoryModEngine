package com.dimalab.storymodengine.client.replay

import com.dimalab.storymodengine.common.cinematic.anchor.CutsceneFrame
import com.dimalab.storymodengine.common.cinematic.track.TakeTrack

object CutsceneTakes {

    const val OWNER = "cutscene"
    private const val PREROLL_TICKS = 20

    private class Active(var clip: TakeTrack.Clip, val playback: TakePlayback)

    private val active = LinkedHashMap<String, Active>()

    @JvmStatic
    fun apply(track: TakeTrack?, tick: Int, playing: Boolean, frame: CutsceneFrame?) {
        if (track == null || track.isEmpty) {
            clear()
            return
        }
        val wanted = LinkedHashMap<String, TakeTrack.Clip>()
        val counts = HashMap<String, Int>()
        for (clip in track.clips()) {
            if (tick < clip.startTick() - PREROLL_TICKS || tick >= clip.endTick()) continue
            val index = counts.merge(clip.take(), 1, Int::plus)!!
            wanted["${clip.take()}#$index"] = clip
        }
        val iterator = active.entries.iterator()
        while (iterator.hasNext()) {
            val (key, state) = iterator.next()
            if (key !in wanted || state.playback.closed) {
                state.playback.close()
                iterator.remove()
            }
        }
        for ((key, clip) in wanted) {
            val id = TakeLibrary.parse(clip.take()) ?: continue
            val options = options(clip, frame)
            val state = active[key]?.takeIf { it.playback.id == id } ?: run {
                active.remove(key)?.playback?.close()
                Active(clip, TakePlayback(id, OWNER, options)).also { active[key] = it }
            }
            state.clip = clip
            state.playback.options = options
            if (clip.isActiveAt(tick)) state.playback.request(clip.takeTick(if (playing) tick + 1 else tick), playing)
        }
    }

    fun options(clip: TakeTrack.Clip, frame: CutsceneFrame?): TakeOptions {
        val pivot = clip.pivot()
        val transform = if (clip.followOrigin() && pivot != null && frame != null) {
            TakeTransform(pivot.x(), pivot.y(), pivot.z(), frame.x().toDouble(), frame.y().toDouble(), frame.z().toDouble(), frame.yaw() - pivot.yaw())
        } else {
            TakeTransform.IDENTITY
        }
        return TakeOptions(
            transform = transform,
            excluded = clip.excluded(),
            blocks = clip.blocks(),
            sounds = clip.sounds(),
            particles = clip.particles(),
            environment = clip.environment(),
            hideLive = clip.hideLive(),
            volume = clip.volume(),
        )
    }

    @JvmStatic
    fun ready(): Boolean = active.values.all { it.playback.ready || it.playback.failure != null }

    @JvmStatic
    fun clear() {
        active.values.forEach { it.playback.close() }
        active.clear()
    }
}

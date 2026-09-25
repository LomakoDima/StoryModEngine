package com.dimalab.storymodengine.client.editor.assets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.ui.UiCanvas
import com.dimalab.storymodengine.client.ui.render.UiImageTextures
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.client.resources.sounds.Sound
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.client.sounds.SoundManager
import net.minecraft.client.sounds.WeighedSoundEvents
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraft.util.RandomSource
import net.minecraft.util.valueproviders.ConstantFloat

class TextureInfo(
    val width: Int,
    val height: Int,
    val frameWidth: Int,
    val frameHeight: Int,
    val frames: List<Pair<Int, Int>>,
    val interpolated: Boolean,
) {
    val columns: Int get() = (width / frameWidth).coerceAtLeast(1)
    val totalTicks: Int get() = frames.sumOf { it.second }.coerceAtLeast(1)
    val animated: Boolean get() = frames.size > 1

    fun positionAt(nanos: Long): Int {
        if (!animated) return 0
        var tick = ((nanos / 50_000_000L) % totalTicks).toInt()
        for ((position, frame) in frames.withIndex()) {
            if (tick < frame.second) return position
            tick -= frame.second
        }
        return frames.lastIndex
    }

    fun frameAt(nanos: Long): Int = frames.getOrNull(positionAt(nanos))?.first ?: 0

    fun frameAtPosition(position: Int): Int = frames.getOrNull(position.coerceIn(0, frames.lastIndex.coerceAtLeast(0)))?.first ?: 0
}

private class FileSoundInstance(private val file: ResourceLocation, volume: Float, pitch: Float) :
    SimpleSoundInstance(file, SoundSource.MASTER, volume, pitch, RandomSource.create(), false, 0, SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true) {

    override fun resolve(manager: SoundManager): WeighedSoundEvents {
        val path = file.path.removePrefix("sounds/").removeSuffix(".ogg")
        sound = Sound("${file.namespace}:$path", ConstantFloat.of(1f), ConstantFloat.of(1f), 1, Sound.Type.FILE, true, false, 16)
        return WeighedSoundEvents(file, null)
    }
}

object AssetPreviews {

    private val textures = HashMap<ResourceLocation, TextureInfo?>()
    private var playing: SoundInstance? = null

    var playingKey by mutableStateOf<String?>(null)
        private set

    fun invalidate() {
        textures.clear()
        stopSound()
    }

    fun cached(entry: AssetEntry): TextureInfo? = textures[entry.id]

    fun texture(entry: AssetEntry): TextureInfo? {
        if (textures.containsKey(entry.id)) return textures[entry.id]
        val resolved = UiImageTextures.resolve(entry.id.toString())
        if (resolved == null) {
            textures[entry.id] = null
            return null
        }
        val width = resolved.width
        val height = resolved.height
        var info = TextureInfo(width, height, width, height, listOf(0 to 1), false)
        if (entry.kind == AssetKind.TEXTURE) {
            try {
                val resource = Minecraft.getInstance().resourceManager.getResource(entry.id).orElse(null)
                val section = resource?.metadata()?.getSection(AnimationMetadataSection.SERIALIZER)?.orElse(null)
                if (section != null) {
                    val frameSize = section.calculateFrameSize(width, height)
                    val frames = ArrayList<Pair<Int, Int>>()
                    section.forEachFrame { index, time -> frames += index to time.coerceAtLeast(1) }
                    val count = (width / frameSize.width().coerceAtLeast(1)) * (height / frameSize.height().coerceAtLeast(1))
                    if (frames.isEmpty()) {
                        for (i in 0 until count.coerceAtLeast(1)) frames += i to section.defaultFrameTime.coerceAtLeast(1)
                    }
                    info = TextureInfo(width, height, frameSize.width(), frameSize.height(), frames, section.isInterpolatedFrames)
                }
            } catch (e: Exception) {
                info = TextureInfo(width, height, width, height, listOf(0 to 1), false)
            }
        }
        textures[entry.id] = info
        return info
    }

    fun sequencePosition(entry: AssetEntry, nanos: Long, positionOverride: Int? = null): Int {
        if (entry.frames.isEmpty()) return 0
        if (positionOverride != null) return positionOverride.coerceIn(0, entry.frames.lastIndex)
        return ((nanos / 125_000_000L) % entry.frames.size).toInt()
    }

    fun drawTexture(canvas: UiCanvas, entry: AssetEntry, x: Float, y: Float, w: Float, h: Float, positionOverride: Int? = null) {
        if (entry.sequence) {
            val frame = entry.frames[sequencePosition(entry, canvas.frameNanos, positionOverride)]
            val resolved = UiImageTextures.resolve(frame.toString())
            val aspect = if (resolved == null || resolved.height == 0) 1f else resolved.width / resolved.height.toFloat()
            var drawW = w
            var drawH = h
            if (aspect > 1f) drawH = w / aspect else drawW = h * aspect
            canvas.imageRegion(frame.toString(), x + (w - drawW) / 2f, y + (h - drawH) / 2f, drawW, drawH, 0f, 0f, 1f, 1f)
            return
        }
        val info = texture(entry) ?: return
        val frame = if (positionOverride != null) info.frameAtPosition(positionOverride) else info.frameAt(canvas.frameNanos)
        val column = frame % info.columns
        val row = frame / info.columns
        val u0 = column * info.frameWidth / info.width.toFloat()
        val v0 = row * info.frameHeight / info.height.toFloat()
        val u1 = (column + 1) * info.frameWidth / info.width.toFloat()
        val v1 = (row + 1) * info.frameHeight / info.height.toFloat()
        val aspect = info.frameWidth / info.frameHeight.toFloat()
        var drawW = w
        var drawH = h
        if (aspect > 1f) drawH = w / aspect else drawW = h * aspect
        canvas.imageRegion(entry.id.toString(), x + (w - drawW) / 2f, y + (h - drawH) / 2f, drawW, drawH, u0, v0, u1, v1)
    }

    fun toggleSound(entry: AssetEntry, volume: Float = 1f, pitch: Float = 1f) {
        if (playingKey == entry.key && isPlaying()) {
            stopSound()
            return
        }
        playSound(entry, volume, pitch)
    }

    fun playSound(entry: AssetEntry, volume: Float = 1f, pitch: Float = 1f) {
        stopSound()
        val manager = Minecraft.getInstance().soundManager
        val instance: SoundInstance = when (entry.kind) {
            AssetKind.SOUND_EVENT -> SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(entry.id), pitch, volume)
            AssetKind.SOUND_FILE -> FileSoundInstance(entry.id, volume, pitch)
            else -> return
        }
        manager.play(instance)
        playing = instance
        playingKey = entry.key
    }

    fun playFile(file: ResourceLocation, key: String, volume: Float = 1f, pitch: Float = 1f) {
        stopSound()
        val instance = FileSoundInstance(file, volume, pitch)
        Minecraft.getInstance().soundManager.play(instance)
        playing = instance
        playingKey = key
    }

    fun playEvent(event: ResourceLocation, key: String, volume: Float = 1f, pitch: Float = 1f) {
        stopSound()
        val instance = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(event), pitch, volume)
        Minecraft.getInstance().soundManager.play(instance)
        playing = instance
        playingKey = key
    }

    fun isPlaying(): Boolean {
        val instance = playing ?: return false
        val active = Minecraft.getInstance().soundManager.isActive(instance)
        if (!active && playingKey != null) {
            playingKey = null
            playing = null
        }
        return active
    }

    fun stopSound() {
        playing?.let { Minecraft.getInstance().soundManager.stop(it) }
        playing = null
        playingKey = null
    }

    fun soundInfo(entry: AssetEntry): List<Pair<String, String>> {
        val events = Minecraft.getInstance().soundManager.getSoundEvent(entry.id) ?: return emptyList()
        val lines = ArrayList<Pair<String, String>>()
        events.subtitle?.let { lines += "Субтитр" to it.string }
        lines += "Вес" to events.weight.toString()
        return lines
    }
}

package com.dimalab.storymodengine.client.render

object RenderClock {

    @JvmStatic
    @Volatile
    var active = false

    @JvmStatic
    @Volatile
    var freezeServer = false

    var fps = 30
    var holding = false
    private var forcedTicks = 0
    private var resetPartial = false

    fun begin(framesPerSecond: Int, warmupTicks: Int) {
        fps = framesPerSecond.coerceIn(1, 240)
        forcedTicks = warmupTicks
        resetPartial = true
        holding = false
        active = true
    }

    fun end() {
        active = false
        holding = false
        forcedTicks = 0
    }

    val warming: Boolean get() = forcedTicks > 0

    @JvmStatic
    fun consumeReset(): Boolean {
        if (!resetPartial) return false
        resetPartial = false
        return true
    }

    @JvmStatic
    fun nextDelta(): Float {
        if (forcedTicks > 0) {
            forcedTicks--
            return 1f
        }
        if (holding) return 0f
        return 20f / fps
    }
}

package com.dimalab.storymodengine.client.ui.time

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiAnimationDirection
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.animation
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.elevation
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.hud.HudAlignment
import com.dimalab.storymodengine.client.ui.hud.HudAnchor
import com.dimalab.storymodengine.client.ui.hud.UiHudDefinition
import com.dimalab.storymodengine.client.ui.hud.UiHudLayer
import com.dimalab.storymodengine.client.ui.motion.UiEasing
import com.dimalab.storymodengine.client.ui.motion.keyframes
import com.dimalab.storymodengine.client.ui.opacity
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.common.ui.timer.TimerSnapshot
import kotlinx.coroutines.isActive
import net.minecraft.client.Minecraft
import java.util.Locale
import kotlin.math.floor

object UiGameClock {

    fun nowTicks(): Double {
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: return 0.0
        return level.gameTime + minecraft.frameTime.toDouble()
    }

    fun dayTicks(): Double {
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: return 0.0
        return level.dayTime + minecraft.frameTime.toDouble()
    }
}

enum class UiTimeFormat {
    MM_SS, HH_MM_SS, SECONDS_TENTHS, COMPACT;

    fun format(seconds: Double): String {
        val clamped = seconds.coerceAtLeast(0.0)
        val whole = floor(clamped).toLong()
        val hours = whole / 3600
        val minutes = (whole % 3600) / 60
        val secs = whole % 60
        return when (this) {
            MM_SS -> String.format(Locale.ROOT, "%02d:%02d", whole / 60, secs)
            HH_MM_SS -> String.format(Locale.ROOT, "%02d:%02d:%02d", hours, minutes, secs)
            SECONDS_TENTHS -> String.format(Locale.ROOT, "%.1f", floor(clamped * 10.0) / 10.0)
            COMPACT -> when {
                hours > 0 -> "${hours}ч ${String.format(Locale.ROOT, "%02d", minutes)}м"
                minutes > 0 -> "${minutes}м ${String.format(Locale.ROOT, "%02d", secs)}с"
                else -> "${secs}с"
            }
        }
    }
}

private val UrgentPulse = keyframes("sme_timer_urgent") {
    at(0f) { opacity(1f) }
    at(1f) { opacity(0.45f) }
}

@Composable
private fun TickingText(
    compute: () -> Pair<String, Boolean>,
    urgentColor: Int,
    modifier: Modifier,
) {
    val colors = LocalUiTheme.current.colors
    val latest by rememberUpdatedState(compute)
    var shown by remember { mutableStateOf(compute()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            withFrameNanos { }
            val next = latest()
            if (next != shown) shown = next
        }
    }
    val (text, urgent) = shown
    Text(
        text,
        modifier = Modifier
            .textWrap(false)
            .foreground(if (urgent) urgentColor else colors.text)
            .then(if (urgent) Modifier.animation(UrgentPulse, 500L, UiEasing.EASE_IN_OUT, iterationCount = Float.POSITIVE_INFINITY, direction = UiAnimationDirection.ALTERNATE) else Modifier)
            .then(modifier),
    )
}

@Composable
fun Countdown(
    endGameTick: Long,
    format: UiTimeFormat = UiTimeFormat.MM_SS,
    urgentBelowSeconds: Double = 10.0,
    onFinished: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalUiTheme.current.colors
    val finished by rememberUpdatedState(onFinished)
    var fired by remember(endGameTick) { mutableStateOf(false) }
    TickingText(
        compute = {
            val remaining = (endGameTick - UiGameClock.nowTicks()) / 20.0
            if (remaining <= 0.0 && !fired) {
                fired = true
                finished?.invoke()
            }
            format.format(remaining) to (remaining in 0.0..urgentBelowSeconds)
        },
        urgentColor = colors.danger,
        modifier = modifier,
    )
}

@Composable
fun Stopwatch(startGameTick: Long, format: UiTimeFormat = UiTimeFormat.MM_SS, modifier: Modifier = Modifier) {
    val colors = LocalUiTheme.current.colors
    TickingText(
        compute = { format.format((UiGameClock.nowTicks() - startGameTick) / 20.0) to false },
        urgentColor = colors.danger,
        modifier = modifier,
    )
}

class UiStopwatchState {
    var running by mutableStateOf(false)
        private set
    private var accumulatedNanos = 0L
    private var startedAt = 0L
    val laps = mutableStateListOf<Double>()

    fun elapsedSeconds(): Double {
        val live = if (running) System.nanoTime() - startedAt else 0L
        return (accumulatedNanos + live) / 1_000_000_000.0
    }

    fun start() {
        if (running) return
        startedAt = System.nanoTime()
        running = true
    }

    fun pause() {
        if (!running) return
        accumulatedNanos += System.nanoTime() - startedAt
        running = false
    }

    fun toggle() = if (running) pause() else start()

    fun lap() {
        laps.add(0, elapsedSeconds())
    }

    fun reset() {
        running = false
        accumulatedNanos = 0L
        laps.clear()
    }
}

@Composable
fun rememberStopwatchState(): UiStopwatchState = remember { UiStopwatchState() }

@Composable
fun LocalStopwatch(state: UiStopwatchState, format: UiTimeFormat = UiTimeFormat.SECONDS_TENTHS, modifier: Modifier = Modifier) {
    val colors = LocalUiTheme.current.colors
    TickingText(compute = { format.format(state.elapsedSeconds()) to false }, urgentColor = colors.danger, modifier = modifier)
}

@Composable
fun GameClock(showDay: Boolean = true, modifier: Modifier = Modifier) {
    val colors = LocalUiTheme.current.colors
    TickingText(
        compute = {
            val ticks = UiGameClock.dayTicks()
            val day = floor(ticks / 24000.0).toLong() + 1
            val inDay = ((ticks % 24000.0) + 24000.0) % 24000.0
            val totalMinutes = ((inDay / 1000.0 + 6.0) % 24.0 * 60.0).toLong()
            val clock = String.format(Locale.ROOT, "%02d:%02d", totalMinutes / 60, totalMinutes % 60)
            (if (showDay) "День $day, $clock" else clock) to false
        },
        urgentColor = colors.danger,
        modifier = modifier,
    )
}

object ClientHudTimers {
    internal val timers = mutableStateListOf<TimerSnapshot>()

    @JvmStatic
    fun replaceAll(snapshots: List<TimerSnapshot>) {
        timers.clear()
        timers.addAll(snapshots)
    }
}

internal val TimerHudDefinition = UiHudDefinition("storymodengine:timers", UiHudLayer.HUD) { TimerHud() }

@Composable
private fun TimerHud() {
    if (ClientHudTimers.timers.isEmpty()) {
        return
    }
    val theme = LocalUiTheme.current
    val colors = theme.colors
    HudAnchor(HudAlignment.TOP_CENTER) {
        Column(modifier = Modifier.gap(3f).alignItems(UiAlign.CENTER, UiAlign.START)) {
            for (timer in ClientHudTimers.timers.toList()) {
                key(timer.id()) {
                    Row(
                        modifier = Modifier
                            .gap(6f)
                            .padding(8f, 3f)
                            .alignItems(UiAlign.START, UiAlign.CENTER)
                            .background(withAlpha(colors.surface, 0xD0))
                            .border(1f, withAlpha(colors.border, 0xA0), theme.radius * 2f)
                            .then(theme.elevation(1)),
                    ) {
                        if (timer.title().isNotEmpty()) {
                            Text(timer.title(), modifier = Modifier.foreground(colors.textMuted).textWrap(false))
                        }
                        if (timer.countdown()) {
                            Countdown(timer.gameTick(), modifier = Modifier.fontStyle(bold = true))
                        } else {
                            Stopwatch(timer.gameTick(), modifier = Modifier.fontStyle(bold = true))
                        }
                    }
                }
            }
        }
    }
}

package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.common.text.RichTextDocument
import com.dimalab.storymodengine.common.text.RichTextMarkup

class UiTypewriter(
    var charactersPerSecond: Float = 40f,
    var punctuationPauses: Boolean = true,
) {
    var document: RichTextDocument by mutableStateOf(RichTextDocument.EMPTY)
        private set

    var revealed: Int by mutableStateOf(0)
        private set

    var generation: Int by mutableStateOf(0)
        private set

    val isComplete: Boolean get() = revealed >= document.unitCount()

    var onReveal: ((index: Int, codePoint: Int) -> Unit)? = null

    private var revealTimes = LongArray(0)
    private var costs = LongArray(0)
    private var lastFrameNanos = -1L
    private var budgetNanos = 0L

    fun start(markup: String, instant: Boolean = false) = start(RichTextMarkup.parse(markup), instant)

    fun start(document: RichTextDocument, instant: Boolean = false) {
        this.document = document
        val count = document.unitCount()
        revealTimes = LongArray(count) { SHOWN_LONG_AGO }
        costs = LongArray(count) { costOf(document, it) }
        lastFrameNanos = -1L
        budgetNanos = 0L
        revealed = if (instant) count else 0
        generation++
    }

    fun skip() {
        val count = document.unitCount()
        if (revealed >= count) {
            return
        }
        for (index in revealed until count) {
            revealTimes[index] = SHOWN_LONG_AGO
        }
        revealed = count
    }

    fun advance(frameNanos: Long) {
        val count = document.unitCount()
        var shown = revealed
        if (shown >= count) {
            return
        }
        if (lastFrameNanos < 0L) {
            lastFrameNanos = frameNanos
            return
        }
        budgetNanos += (frameNanos - lastFrameNanos).coerceIn(0L, MAX_FRAME_NANOS)
        lastFrameNanos = frameNanos
        while (shown < count && budgetNanos >= costs[shown]) {
            budgetNanos -= costs[shown]
            revealTimes[shown] = frameNanos - budgetNanos
            onReveal?.invoke(shown, document.unitCodePoints()[shown])
            shown++
        }
        revealed = shown
    }

    fun revealNanos(index: Int): Long = revealTimes.getOrElse(index) { SHOWN_LONG_AGO }

    private fun costOf(document: RichTextDocument, index: Int): Long {
        val speed = (charactersPerSecond * document.unitSpeeds()[index]).coerceAtLeast(0.1f)
        var nanos = (1_000_000_000.0 / speed).toLong()
        nanos += document.pauseTicks()[index] * NANOS_PER_TICK
        if (punctuationPauses && index > 0 && document.unitCodePoints()[index] == ' '.code) {
            nanos += when (document.unitCodePoints()[index - 1].toChar()) {
                '.', '!', '?', '…' -> SENTENCE_PAUSE_NANOS
                ',', ';', ':' -> CLAUSE_PAUSE_NANOS
                else -> 0L
            }
        }
        return nanos
    }

    private companion object {
        const val SHOWN_LONG_AGO = Long.MIN_VALUE / 4
        const val NANOS_PER_TICK = 50_000_000L
        const val SENTENCE_PAUSE_NANOS = 300_000_000L
        const val CLAUSE_PAUSE_NANOS = 120_000_000L
        const val MAX_FRAME_NANOS = 250_000_000L
    }
}

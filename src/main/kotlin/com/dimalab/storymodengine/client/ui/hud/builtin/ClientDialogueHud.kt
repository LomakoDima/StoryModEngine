package com.dimalab.storymodengine.client.ui.hud.builtin

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.api.dialogue.TextRevealMode
import com.dimalab.storymodengine.client.dialogue.DialogueContinueKeyMapping
import com.dimalab.storymodengine.client.dialogue.DialogueStyle
import com.dimalab.storymodengine.common.dialogue.DialogueChoice
import com.dimalab.storymodengine.common.dialogue.DialogueLine
import com.dimalab.storymodengine.common.dialogue.network.DialogueChoicePacket
import com.dimalab.storymodengine.common.network.Network
import net.minecraft.resources.ResourceLocation
import com.dimalab.storymodengine.client.ui.UiTypewriter
import com.dimalab.storymodengine.common.dialogue.DialogueSpeakerRegistry
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.sounds.SoundEvent

object ClientDialogueHud {

    class Choice(val id: String, val text: String)

    var dialogueId: ResourceLocation? by mutableStateOf(null)
        private set
    var line: DialogueLine? by mutableStateOf(null)
        private set
    var style: DialogueStyle by mutableStateOf(DialogueStyle.DEFAULT)
        private set

    val typewriter = UiTypewriter()
    var visible: Boolean by mutableStateOf(false)
        private set
    var choices: List<Choice> by mutableStateOf(emptyList())
        private set

    var highlight: Int by mutableStateOf(0)

    private var lettersSinceSound = 0
    private val random = java.util.Random()

    init {
        typewriter.onReveal = { _, codePoint -> onLetter(codePoint) }
    }

    private var continueWasDown = false
    private var choiceSent = false

    @JvmStatic
    fun showLine(dialogueId: ResourceLocation, line: DialogueLine, style: DialogueStyle) {
        this.dialogueId = dialogueId
        this.line = line
        this.style = style
        choices = emptyList()
        choiceSent = false
        val mode = line.revealMode() ?: style.revealMode()
        typewriter.charactersPerSecond = (line.charactersPerTick() ?: style.charactersPerTick()).coerceAtLeast(1) * TICKS_PER_SECOND
        lettersSinceSound = 0
        typewriter.start(line.text(), instant = mode == TextRevealMode.INSTANT)
        visible = true
    }

    @JvmStatic
    fun showChoices(dialogueId: ResourceLocation, options: List<DialogueChoice>) {
        this.dialogueId = dialogueId
        choices = options.map { Choice(it.id(), it.text()) }
        highlight = 0
        choiceSent = false
        typewriter.skip()
        visible = true
    }

    @JvmStatic
    fun hide() {
        visible = false
        choices = emptyList()
    }

    @JvmStatic
    fun reset() {
        visible = false
        choices = emptyList()
        line = null
        dialogueId = null
    }

    fun choose(index: Int) {
        val id = dialogueId ?: return
        val choice = choices.getOrNull(index) ?: return
        if (choiceSent) {
            return
        }
        choiceSent = true
        Network.sendToServer(DialogueChoicePacket(id, choice.id))
    }

    private fun onLetter(codePoint: Int) {
        if (codePoint == ' '.code) {
            return
        }
        val speaker = line?.speaker()?.let { DialogueSpeakerRegistry.get(it) }
        val sound = speaker?.typingSound() ?: style.typingSound() ?: return
        if (lettersSinceSound++ % style.typingSoundEvery().coerceAtLeast(1) != 0) {
            return
        }
        val pitch = (speaker?.typingPitch() ?: 1f) * (0.92f + random.nextFloat() * 0.16f)
        Minecraft.getInstance().soundManager.play(
            SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(sound), pitch, TYPING_VOLUME),
        )
    }

    @JvmStatic
    fun onClientTick() {
        val current = line
        if (current == null || !visible) {
            continueWasDown = false
            return
        }
        val down = DialogueContinueKeyMapping.CONTINUE.isDown
        if (down && !continueWasDown && choices.isEmpty()) {
            if (!typewriter.isComplete) {
                typewriter.skip()
            } else {
                dialogueId?.let { Network.sendToServer(DialogueChoicePacket(it, "continue")) }
            }
        }
        continueWasDown = down
    }

    private const val TICKS_PER_SECOND = 20f
    private const val TYPING_VOLUME = 0.3f
}

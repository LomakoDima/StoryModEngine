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
import kotlin.math.min

/**
 * What the dialogue HUD shows, as Compose state: the current line and its style, how much of it the typewriter has
 * revealed, and the choices on offer. `ClientDialoguePlayer` drives it from dialogue packets; [DialogueHud] draws it.
 *
 * The line stays set after [hide], so its exit animation still has something to show; [visible] is what turns it off.
 */
object ClientDialogueHud {

    class Choice(val id: String, val text: String)

    var dialogueId: ResourceLocation? by mutableStateOf(null)
        private set
    var line: DialogueLine? by mutableStateOf(null)
        private set
    var style: DialogueStyle by mutableStateOf(DialogueStyle.DEFAULT)
        private set
    var revealed: Int by mutableStateOf(0)
        private set
    var visible: Boolean by mutableStateOf(false)
        private set
    var choices: List<Choice> by mutableStateOf(emptyList())
        private set

    /** The choice under the pointer or picked out with the arrow keys. */
    var highlight: Int by mutableStateOf(0)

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
        revealed = if (mode == TextRevealMode.INSTANT) line.text().length else 0
        visible = true
    }

    /** Offers [options]; the line before them stays up above the choices. */
    @JvmStatic
    fun showChoices(dialogueId: ResourceLocation, options: List<DialogueChoice>) {
        this.dialogueId = dialogueId
        choices = options.map { Choice(it.id(), it.text()) }
        highlight = 0
        choiceSent = false
        line?.let { revealed = it.text().length }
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

    /** Sends choice [index]; later presses are ignored until the server's next step arrives. */
    fun choose(index: Int) {
        val id = dialogueId ?: return
        val choice = choices.getOrNull(index) ?: return
        if (choiceSent) {
            return
        }
        choiceSent = true
        Network.sendToServer(DialogueChoicePacket(id, choice.id))
    }

    /** Each client tick: the typewriter advances, and the continue key reveals the rest of a line or moves past it. */
    @JvmStatic
    fun onClientTick() {
        val current = line
        if (current == null || !visible) {
            continueWasDown = false
            return
        }
        val length = current.text().length
        if (revealed < length) {
            val perTick = (current.charactersPerTick() ?: style.charactersPerTick()).coerceAtLeast(1)
            revealed = min(length, revealed + perTick)
        }
        val down = DialogueContinueKeyMapping.CONTINUE.isDown
        if (down && !continueWasDown && choices.isEmpty()) {
            if (revealed < length) {
                revealed = length
            } else {
                dialogueId?.let { Network.sendToServer(DialogueChoicePacket(it, "continue")) }
            }
        }
        continueWasDown = down
    }
}

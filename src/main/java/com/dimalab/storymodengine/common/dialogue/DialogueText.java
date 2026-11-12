package com.dimalab.storymodengine.common.dialogue;

import com.dimalab.storymodengine.common.flow.FlowContext;

public final class DialogueText {

    public interface Resolver {
        String resolve(FlowContext context, String text);
    }

    private static volatile Resolver resolver = (context, text) -> text;

    private DialogueText() {
    }

    public static void resolver(Resolver value) {
        resolver = value == null ? (context, text) -> text : value;
    }

    public static String resolve(FlowContext context, String text) {
        return text == null ? null : resolver.resolve(context, text);
    }

    static DialogueLine line(FlowContext context, DialogueLine line) {
        String text = resolve(context, line.text());
        if (text == null || text.equals(line.text())) return line;
        return new DialogueLine(line.speaker(), text, line.portrait(), line.emotion(), line.voiceId(), line.durationTicks(),
                line.revealMode(), line.charactersPerTick(), line.mode(), line.animation(), line.nameColor());
    }

    static DialogueChoice choice(FlowContext context, DialogueChoice choice) {
        String text = resolve(context, choice.text());
        if (text == null || text.equals(choice.text())) return choice;
        return new DialogueChoice(choice.id(), text, choice.condition(), choice.targetNodeId(), choice.command());
    }
}

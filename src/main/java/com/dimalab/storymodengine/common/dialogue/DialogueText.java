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
        return line.withText(resolve(context, line.text()));
    }

    static DialogueChoice choice(FlowContext context, DialogueChoice choice) {
        return choice.withText(resolve(context, choice.text()));
    }
}

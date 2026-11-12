package com.dimalab.storymodengine.common.scripting.validation;

import com.dimalab.storymodengine.common.scripting.ast.ChoiceGroupNode;
import com.dimalab.storymodengine.common.scripting.ast.ChoiceNode;
import com.dimalab.storymodengine.common.scripting.ast.DialogueDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.DialogueEntryNode;
import com.dimalab.storymodengine.common.scripting.ast.DialogueNodeNode;
import com.dimalab.storymodengine.common.scripting.ast.LineEntryNode;
import com.dimalab.storymodengine.common.scripting.ast.SmeNode;
import com.dimalab.storymodengine.common.scripting.ast.SourcePos;
import com.dimalab.storymodengine.common.text.RichTextDocument;
import com.dimalab.storymodengine.common.text.RichTextMarkup;

public final class MarkupPass {

    private MarkupPass() {
    }

    public static void run(ValidationContext ctx) {
        for (SmeNode decl : ctx.story().declarations()) {
            if (!(decl instanceof DialogueDeclNode dialogue)) {
                continue;
            }
            for (DialogueNodeNode node : dialogue.nodes()) {
                for (DialogueEntryNode entry : node.entries()) {
                    if (entry instanceof LineEntryNode line) {
                        check(ctx, line.pos(), line.text());
                    } else if (entry instanceof ChoiceGroupNode group) {
                        for (ChoiceNode choice : group.options()) {
                            check(ctx, choice.pos(), choice.text());
                        }
                    }
                }
            }
        }
    }

    private static void check(ValidationContext ctx, SourcePos pos, String text) {
        for (RichTextDocument.Diagnostic diagnostic : RichTextMarkup.parse(com.dimalab.storymodengine.common.scripting.parser.SmeParser.unescape(text)).diagnostics()) {
            ctx.warn(pos, "SME510", "Text markup: " + diagnostic.message());
        }
    }
}

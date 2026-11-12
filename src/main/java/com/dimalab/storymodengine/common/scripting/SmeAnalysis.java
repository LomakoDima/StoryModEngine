package com.dimalab.storymodengine.common.scripting;

import com.dimalab.storymodengine.common.scripting.ast.ContainerDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.DialogueDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.NpcDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.QuestDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.SequenceDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.ShopDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.SmeNode;
import com.dimalab.storymodengine.common.scripting.ast.StoryNode;
import com.dimalab.storymodengine.common.scripting.ast.TradeDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.TriggerDeclNode;
import com.dimalab.storymodengine.common.scripting.diagnostics.SmeDiagnostic;
import com.dimalab.storymodengine.common.scripting.lexer.LexResult;
import com.dimalab.storymodengine.common.scripting.lexer.SmeLexer;
import com.dimalab.storymodengine.common.scripting.parser.ParseResult;
import com.dimalab.storymodengine.common.scripting.parser.SmeParser;
import com.dimalab.storymodengine.common.scripting.registry.SmeSourceRegistry;
import com.dimalab.storymodengine.common.scripting.validation.SmeValidator;
import com.dimalab.storymodengine.common.scripting.validation.StoryValidationResult;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public final class SmeAnalysis {

    private SmeAnalysis() {
    }

    public static Result analyze(String file, String source, boolean validate) {
        List<SmeDiagnostic> diagnostics = new ArrayList<>();
        LexResult lex;
        ParseResult parsed;
        try {
            lex = SmeLexer.lex(file, source);
            diagnostics.addAll(lex.diagnostics());
            parsed = SmeParser.parse(file, lex.tokens());
            diagnostics.addAll(parsed.diagnostics());
        } catch (RuntimeException e) {
            return new Result(diagnostics, List.of(), List.of(), e.toString());
        }
        List<Declaration> declarations = declarations(parsed.stories());
        List<SmeSymbols.Symbol> symbols = new ArrayList<>(SmeSymbols.local(file, parsed.stories()));
        if (validate) {
            try {
                symbols.addAll(SmeSymbols.project(file, SmeSourceRegistry.snapshot()));
            } catch (RuntimeException e) {
                return new Result(sorted(diagnostics), declarations, symbols, e.toString());
            }
        }
        if (validate && !parsed.stories().isEmpty()) {
            Map<String, String> snapshot = SmeSourceRegistry.snapshot();
            try {
                for (StoryNode story : parsed.stories()) {
                    SmeSourceRegistry.claimAll(file, story);
                }
                for (StoryValidationResult result : SmeValidator.validate(file, parsed.stories())) {
                    diagnostics.addAll(result.diagnostics());
                }
            } catch (RuntimeException e) {
                return new Result(sorted(diagnostics), declarations, symbols, e.toString());
            } finally {
                SmeSourceRegistry.restore(snapshot);
            }
        }
        return new Result(sorted(diagnostics), declarations, symbols, null);
    }

    private static List<SmeDiagnostic> sorted(List<SmeDiagnostic> diagnostics) {
        List<SmeDiagnostic> out = new ArrayList<>(diagnostics);
        out.sort(Comparator.comparingInt((SmeDiagnostic d) -> d.pos().line()).thenComparingInt(d -> d.pos().column()));
        return out;
    }

    private static List<Declaration> declarations(List<StoryNode> stories) {
        List<Declaration> out = new ArrayList<>();
        for (StoryNode story : stories) {
            out.add(new Declaration("story", story.id(), story.pos().line(), 0));
            for (SmeNode node : story.declarations()) {
                Declaration declaration = declaration(node);
                if (declaration != null) {
                    out.add(declaration);
                }
                if (node instanceof NpcDeclNode npc) {
                    for (var handler : npc.handlers()) {
                        out.add(new Declaration("on", "on " + handler.event(), handler.pos().line(), 2));
                    }
                }
            }
        }
        return out;
    }

    private static Declaration declaration(SmeNode node) {
        int line = node.pos().line();
        if (node instanceof DialogueDeclNode d) return new Declaration("dialogue", d.id(), line, 1);
        if (node instanceof QuestDeclNode q) return new Declaration("quest", q.id(), line, 1);
        if (node instanceof TriggerDeclNode t) return new Declaration("trigger", triggerLabel(t), line, 1);
        if (node instanceof SequenceDeclNode s && s.id() != null) return new Declaration("sequence", s.id(), line, 1);
        if (node instanceof NpcDeclNode n) return new Declaration("npc", n.name(), line, 1);
        if (node instanceof ShopDeclNode s) return new Declaration("shop", s.name(), line, 1);
        if (node instanceof ContainerDeclNode c) return new Declaration("container", c.name(), line, 1);
        if (node instanceof TradeDeclNode t) return new Declaration("trade", t.name(), line, 1);
        if (node instanceof com.dimalab.storymodengine.common.scripting.ast.ItemDeclNode i) return new Declaration("item", i.id(), line, 1);
        return null;
    }

    private static String triggerLabel(TriggerDeclNode trigger) {
        if (!trigger.id().matches(".*_on_\\d+")) return trigger.id();
        var when = trigger.when();
        if (when instanceof com.dimalab.storymodengine.common.scripting.ast.WhenEntersNode enters) return "on player enters " + enters.zoneName();
        if (when instanceof com.dimalab.storymodengine.common.scripting.ast.WhenTimeNode time) return "on time " + time.dayTime();
        if (when instanceof com.dimalab.storymodengine.common.scripting.ast.WhenEventNode event) return "on " + event.eventName();
        return trigger.id();
    }

    public record Declaration(String kind, String name, int line, int depth) {
    }

    public record Result(List<SmeDiagnostic> diagnostics, List<Declaration> declarations, List<SmeSymbols.Symbol> symbols, String crash) {
    }
}

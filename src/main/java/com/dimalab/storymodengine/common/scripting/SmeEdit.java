package com.dimalab.storymodengine.common.scripting;

import com.dimalab.storymodengine.common.scripting.lexer.SmeLexer;
import com.dimalab.storymodengine.common.scripting.lexer.Token;
import com.dimalab.storymodengine.common.scripting.lexer.TokenType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class SmeEdit {

    private static final Map<String, String> LEGACY_EVENTS = Map.of("onInteract", "interact", "onShiftInteract", "shift_interact");

    public record Handler(String event, int line, int endLine) {
    }

    public record Insertion(int line, int column, String text, int caretLine, int caretColumn) {
    }

    private record Block(int open, int close) {
    }

    private SmeEdit() {
    }

    public static boolean sameNpc(String declared, String templateId) {
        if (declared == null || templateId == null) return false;
        if (declared.equals(templateId)) return true;
        int split = templateId.indexOf(':');
        return split >= 0 && declared.equals(templateId.substring(split + 1));
    }

    public static List<Handler> npcHandlers(String source, String npcName) {
        List<Token> tokens = SmeLexer.lex("edit", source).tokens();
        List<Handler> out = new ArrayList<>();
        Block npc = npcBlock(tokens, npcName);
        if (npc == null) return out;
        int depth = 0;
        for (int i = npc.open() + 1; i < npc.close(); i++) {
            Token t = tokens.get(i);
            if (t.type() == TokenType.LBRACE) {
                depth++;
            } else if (t.type() == TokenType.RBRACE) {
                depth--;
            } else if (depth == 0 && t.type() == TokenType.IDENT) {
                String event = null;
                if (t.text().equals("on") && i + 1 < npc.close() && tokens.get(i + 1).type() == TokenType.IDENT) {
                    event = tokens.get(i + 1).text();
                } else if (LEGACY_EVENTS.containsKey(t.text())) {
                    event = LEGACY_EVENTS.get(t.text());
                }
                if (event == null) continue;
                int open = nextOpen(tokens, i, npc.close());
                if (open < 0) continue;
                int close = matching(tokens, open);
                if (close < 0) continue;
                out.add(new Handler(event, t.pos().line(), tokens.get(close).pos().line()));
                i = close;
            }
        }
        return out;
    }

    public static String handlerText(String source, Handler handler) {
        String[] lines = source.split("\n", -1);
        int from = Math.max(1, handler.line());
        int to = Math.min(lines.length, handler.endLine());
        int indent = Integer.MAX_VALUE;
        for (int i = from; i <= to; i++) {
            String line = lines[i - 1];
            if (line.isBlank()) continue;
            int spaces = 0;
            while (spaces < line.length() && line.charAt(spaces) == ' ') spaces++;
            indent = Math.min(indent, spaces);
        }
        if (indent == Integer.MAX_VALUE) indent = 0;
        StringBuilder out = new StringBuilder();
        for (int i = from; i <= to; i++) {
            String line = lines[i - 1];
            if (out.length() > 0) out.append('\n');
            out.append(line.length() >= indent ? line.substring(indent) : line.strip());
        }
        return out.toString();
    }

    public static Insertion addNpcHandler(String source, String npcName, String event) {
        List<Token> tokens = SmeLexer.lex("edit", source).tokens();
        String header = event.equals("near") ? "on near 6 {" : "on " + event + " {";
        Block npc = npcBlock(tokens, npcName);
        if (npc != null) {
            Token keyword = tokens.get(npc.open() - 2);
            String indent = " ".repeat(Math.max(0, keyword.pos().column() - 1));
            String body = indent + "    " + header + "\n" + indent + "        \n" + indent + "    }\n";
            return before(source, tokens.get(npc.close()), body, indent, 1, indent.length() + 8);
        }
        Block story = storyBlock(tokens);
        if (story == null) return null;
        Token keyword = tokens.get(story.open() - 2);
        String indent = " ".repeat(Math.max(0, keyword.pos().column() - 1));
        String body = "\n" + indent + "    npc \"" + npcName + "\" {\n"
                + indent + "        " + header + "\n"
                + indent + "            \n"
                + indent + "        }\n"
                + indent + "    }\n";
        return before(source, tokens.get(story.close()), body, indent, 3, indent.length() + 12);
    }

    private static Insertion before(String source, Token closing, String body, String indent, int caretOffset, int caretColumn) {
        int line = closing.pos().line() - 1;
        int column = closing.pos().column() - 1;
        String[] lines = source.split("\n", -1);
        String text = line < lines.length ? lines[line] : "";
        boolean ownLine = text.substring(0, Math.min(column, text.length())).isBlank();
        if (ownLine) {
            return new Insertion(line, 0, body, line + caretOffset, caretColumn);
        }
        return new Insertion(line, column, "\n" + body + indent, line + 1 + caretOffset, caretColumn);
    }

    private static Block npcBlock(List<Token> tokens, String npcName) {
        for (int i = 0; i + 2 < tokens.size(); i++) {
            Token t = tokens.get(i);
            if (t.type() == TokenType.IDENT && t.text().equals("npc") && tokens.get(i + 1).type() == TokenType.STRING
                    && tokens.get(i + 2).type() == TokenType.LBRACE && sameNpc((String) tokens.get(i + 1).value(), npcName)) {
                int close = matching(tokens, i + 2);
                if (close > 0) return new Block(i + 2, close);
            }
        }
        return null;
    }

    private static Block storyBlock(List<Token> tokens) {
        for (int i = 0; i + 2 < tokens.size(); i++) {
            Token t = tokens.get(i);
            if (t.type() == TokenType.IDENT && t.text().equals("story") && tokens.get(i + 1).type() == TokenType.IDENT
                    && tokens.get(i + 2).type() == TokenType.LBRACE) {
                int close = matching(tokens, i + 2);
                if (close > 0) return new Block(i + 2, close);
            }
        }
        return null;
    }

    private static int nextOpen(List<Token> tokens, int from, int limit) {
        int parens = 0;
        for (int i = from; i < limit; i++) {
            TokenType type = tokens.get(i).type();
            if (type == TokenType.LPAREN) parens++;
            else if (type == TokenType.RPAREN) parens--;
            else if (type == TokenType.LBRACE && parens == 0) return i;
            else if (type == TokenType.RBRACE) return -1;
        }
        return -1;
    }

    private static int matching(List<Token> tokens, int open) {
        int depth = 0;
        for (int i = open; i < tokens.size(); i++) {
            TokenType type = tokens.get(i).type();
            if (type == TokenType.LBRACE) depth++;
            else if (type == TokenType.RBRACE && --depth == 0) return i;
        }
        return -1;
    }

    public static String apply(String source, Insertion insertion) {
        String[] lines = source.split("\n", -1);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) out.append('\n');
            if (i == insertion.line()) {
                String line = lines[i];
                int column = Math.min(insertion.column(), line.length());
                out.append(line, 0, column).append(insertion.text()).append(line.substring(column));
            } else {
                out.append(lines[i]);
            }
        }
        return out.toString();
    }
}

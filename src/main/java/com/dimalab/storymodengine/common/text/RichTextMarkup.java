package com.dimalab.storymodengine.common.text;

import net.minecraft.ChatFormatting;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class RichTextMarkup {

    private static final int MAX_PAUSE_TICKS = 20 * 60;

    private RichTextMarkup() {
    }

    public static RichTextDocument parse(@Nullable String source) {
        if (source == null || source.isEmpty()) {
            return RichTextDocument.EMPTY;
        }
        return new Parser(source).run();
    }

    private static final class Parser {
        private final String source;
        private final List<RichTextDocument.Span> spans = new ArrayList<>();
        private final List<RichTextDocument.Diagnostic> diagnostics = new ArrayList<>();
        private final Deque<Open> stack = new ArrayDeque<>();
        private final StringBuilder text = new StringBuilder();
        private final StringBuilder plain = new StringBuilder();
        private final List<Integer> codePoints = new ArrayList<>();
        private final List<Float> speeds = new ArrayList<>();
        private final Map<Integer, Integer> pauses = new LinkedHashMap<>();

        private record Open(String name, RichTextStyle style) {
        }

        Parser(String source) {
            this.source = source;
        }

        RichTextDocument run() {
            int i = 0;
            while (i < source.length()) {
                char c = source.charAt(i);
                if (c == '<') {
                    int consumed = tryTag(i);
                    if (consumed > 0) {
                        i += consumed;
                        continue;
                    }
                } else if (c == '&') {
                    int consumed = tryEntity(i);
                    if (consumed > 0) {
                        i += consumed;
                        continue;
                    }
                }
                int codePoint = source.codePointAt(i);
                appendText(codePoint);
                i += Character.charCount(codePoint);
            }
            flush();
            int[] units = codePoints.stream().mapToInt(Integer::intValue).toArray();
            float[] unitSpeeds = new float[speeds.size()];
            for (int k = 0; k < unitSpeeds.length; k++) {
                unitSpeeds[k] = speeds.get(k);
            }
            int[] pauseTicks = new int[units.length];
            pauses.forEach((index, ticks) -> {
                if (index < pauseTicks.length) {
                    pauseTicks[index] += ticks;
                }
            });
            return new RichTextDocument(List.copyOf(spans), plain.toString(), units, unitSpeeds, pauseTicks, List.copyOf(diagnostics));
        }

        private RichTextStyle style() {
            Open top = stack.peek();
            return top == null ? RichTextStyle.PLAIN : top.style();
        }

        private void appendText(int codePoint) {
            text.appendCodePoint(codePoint);
            plain.appendCodePoint(codePoint);
            if (codePoint != '\n') {
                codePoints.add(codePoint);
                speeds.add(style().speed());
            }
        }

        private void flush() {
            if (!text.isEmpty()) {
                spans.add(new RichTextDocument.Run(text.toString(), style()));
                text.setLength(0);
            }
        }

        private int tryEntity(int at) {
            for (String[] entity : new String[][] {{"&lt;", "<"}, {"&gt;", ">"}, {"&amp;", "&"}}) {
                if (source.startsWith(entity[0], at)) {
                    appendText(entity[1].charAt(0));
                    return entity[0].length();
                }
            }
            return 0;
        }

        private int tryTag(int at) {
            int end = source.indexOf('>', at + 1);
            int next = source.indexOf('<', at + 1);
            if (end < 0 || (next >= 0 && next < end)) {
                return 0;
            }
            String body = source.substring(at + 1, end).trim();
            boolean closing = body.startsWith("/");
            String content = closing ? body.substring(1).trim() : body;
            if (content.endsWith("/")) {
                content = content.substring(0, content.length() - 1).trim();
            }
            if (content.isEmpty() || !Character.isLetter(content.charAt(0))) {
                return 0;
            }
            int length = end - at + 1;
            if (closing) {
                return close(at, content.toLowerCase(Locale.ROOT)) ? length : 0;
            }
            return open(at, content) ? length : 0;
        }

        private boolean close(int at, String name) {
            boolean found = stack.stream().anyMatch(open -> open.name().equals(name));
            if (!found) {
                diagnostics.add(new RichTextDocument.Diagnostic(at, "</" + name + "> closes nothing"));
                return false;
            }
            flush();
            while (!stack.isEmpty()) {
                Open open = stack.pop();
                if (open.name().equals(name)) {
                    break;
                }
            }
            return true;
        }

        private boolean open(int at, String content) {
            Tag tag = Tag.parse(content);
            if (tag == null) {
                diagnostics.add(new RichTextDocument.Diagnostic(at, "malformed tag <" + content + ">"));
                return false;
            }
            RichTextStyle current = style();
            try {
                switch (tag.name) {
                    case "b" -> push(tag, current.withBold());
                    case "i" -> push(tag, current.withItalic());
                    case "u" -> push(tag, current.withUnderline());
                    case "s" -> push(tag, current.withStrikethrough());
                    case "glitch" -> push(tag, current.withObfuscated());
                    case "color" -> push(tag, current.withColor(color(tag.required())));
                    case "gradient" -> {
                        String[] colors = tag.required().split(":");
                        if (colors.length != 2) {
                            throw new IllegalArgumentException("gradient needs two colours, as in <gradient=#F00:#00F>");
                        }
                        push(tag, current.withEffect(new RichTextEffect.Gradient(color(colors[0]), color(colors[1]), tag.number("speed", 0f))));
                    }
                    case "rainbow" -> push(tag, current.withEffect(new RichTextEffect.Rainbow(tag.number("speed", 0.5f), tag.number("frequency", 0.5f))));
                    case "pulse" -> push(tag, current.withEffect(new RichTextEffect.Pulse(tag.number("speed", 1.5f), tag.number("min", 0.35f))));
                    case "shake" -> push(tag, current.withEffect(new RichTextEffect.Shake(tag.number("amplitude", 1f), tag.number("speed", 12f))));
                    case "wave" -> push(tag, current.withEffect(
                            new RichTextEffect.Wave(tag.number("amplitude", 2f), tag.number("speed", 4f), tag.number("frequency", 0.4f))));
                    case "font" -> {
                        String name = tag.required();
                        if (ResourceLocation.tryParse(name) == null) {
                            throw new IllegalArgumentException("'" + name + "' is not a font name, as in <font=storymodengine:noto_sans>");
                        }
                        push(tag, current.withFont(name));
                    }
                    case "outline" -> push(tag, current.withOutline(new RichTextStyle.Outline(tag.number("width", 1f), color(tag.required()))));
                    case "glow" -> push(tag, current.withGlow(new RichTextStyle.Glow(tag.number("radius", 2f), color(tag.required()))));
                    case "shadow" -> push(tag, current.withShadow(new RichTextStyle.Shadow(
                            tag.number("x", 1f), tag.number("y", 1f), color(tag.required()), tag.number("softness", 0f))));
                    case "speed" -> {
                        float multiplier = Float.parseFloat(tag.required());
                        if (!(multiplier > 0f) || Float.isInfinite(multiplier)) {
                            throw new IllegalArgumentException("speed must be above 0");
                        }
                        push(tag, current.withSpeed(multiplier));
                    }
                    case "item" -> {
                        String itemId = tag.required();
                        int count = (int) tag.number("count", 1f);
                        flush();
                        spans.add(new RichTextDocument.Icon(itemId, Math.max(1, count), current));
                        codePoints.add(RichTextDocument.ICON);
                        speeds.add(current.speed());
                    }
                    case "pause" -> {
                        int ticks = Integer.parseInt(tag.required());
                        if (ticks < 0) {
                            throw new IllegalArgumentException("pause must not be negative");
                        }
                        pauses.merge(codePoints.size(), Math.min(ticks, MAX_PAUSE_TICKS), Integer::sum);
                    }
                    case "br" -> appendText('\n');
                    default -> {
                        diagnostics.add(new RichTextDocument.Diagnostic(at, "unknown tag <" + tag.name + ">"));
                        return false;
                    }
                }
            } catch (IllegalArgumentException e) {
                String reason = e instanceof NumberFormatException ? "not a number" : e.getMessage();
                diagnostics.add(new RichTextDocument.Diagnostic(at, "<" + content + ">: " + reason));
                return false;
            }
            return true;
        }

        private void push(Tag tag, RichTextStyle style) {
            flush();
            stack.push(new Open(tag.name, style));
        }
    }

    private static final class Tag {
        final String name;
        final @Nullable String value;
        final Map<String, String> params;

        private Tag(String name, @Nullable String value, Map<String, String> params) {
            this.name = name;
            this.value = value;
            this.params = params;
        }

        static @Nullable Tag parse(String content) {
            List<String> tokens = tokenize(content);
            if (tokens == null || tokens.isEmpty()) {
                return null;
            }
            String head = tokens.get(0);
            int eq = head.indexOf('=');
            String name = (eq < 0 ? head : head.substring(0, eq)).toLowerCase(Locale.ROOT);
            String value = eq < 0 ? null : unquote(head.substring(eq + 1));
            Map<String, String> params = new LinkedHashMap<>();
            for (int k = 1; k < tokens.size(); k++) {
                String token = tokens.get(k);
                int split = token.indexOf('=');
                if (split <= 0) {
                    return null;
                }
                params.put(token.substring(0, split).toLowerCase(Locale.ROOT), unquote(token.substring(split + 1)));
            }
            return new Tag(name, value, params);
        }

        String required() {
            if (value == null || value.isEmpty()) {
                throw new IllegalArgumentException("needs a value, as in <" + name + "=...>");
            }
            return value;
        }

        float number(String key, float fallback) {
            String raw = params.get(key);
            if (raw == null) {
                return fallback;
            }
            float parsed = Float.parseFloat(raw);
            if (Float.isNaN(parsed) || Float.isInfinite(parsed)) {
                throw new NumberFormatException();
            }
            return parsed;
        }

        private static @Nullable List<String> tokenize(String content) {
            List<String> tokens = new ArrayList<>();
            StringBuilder current = new StringBuilder();
            char quote = 0;
            for (int k = 0; k < content.length(); k++) {
                char c = content.charAt(k);
                if (quote != 0) {
                    current.append(c);
                    if (c == quote) {
                        quote = 0;
                    }
                } else if (c == '\'' || c == '"') {
                    quote = c;
                    current.append(c);
                } else if (Character.isWhitespace(c)) {
                    if (!current.isEmpty()) {
                        tokens.add(current.toString());
                        current.setLength(0);
                    }
                } else {
                    current.append(c);
                }
            }
            if (quote != 0) {
                return null;
            }
            if (!current.isEmpty()) {
                tokens.add(current.toString());
            }
            return tokens;
        }

        private static String unquote(String raw) {
            if (raw.length() >= 2 && (raw.charAt(0) == '\'' || raw.charAt(0) == '"') && raw.charAt(raw.length() - 1) == raw.charAt(0)) {
                return raw.substring(1, raw.length() - 1);
            }
            return raw;
        }
    }

    static int color(String raw) {
        String value = raw.trim();
        if (value.startsWith("#")) {
            String hex = value.substring(1);
            try {
                return switch (hex.length()) {
                    case 3 -> {
                        int r = Character.digit(hex.charAt(0), 16);
                        int g = Character.digit(hex.charAt(1), 16);
                        int b = Character.digit(hex.charAt(2), 16);
                        if (r < 0 || g < 0 || b < 0) {
                            throw new NumberFormatException();
                        }
                        yield 0xFF000000 | (r * 17) << 16 | (g * 17) << 8 | (b * 17);
                    }
                    case 6 -> 0xFF000000 | Integer.parseInt(hex, 16);
                    case 8 -> (int) Long.parseLong(hex, 16);
                    default -> throw new NumberFormatException();
                };
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("'" + raw + "' is not a colour");
            }
        }
        ChatFormatting named = ChatFormatting.getByName(value.toLowerCase(Locale.ROOT));
        if (named == null || named.getColor() == null) {
            throw new IllegalArgumentException("'" + raw + "' is not a colour");
        }
        return 0xFF000000 | named.getColor();
    }
}

package com.dimalab.storymodengine.common.logging;

import com.dimalab.storymodengine.api.logging.LogLevel;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

public final class ChatTemplate {

    public static final ChatTemplate DEFAULT = new ChatTemplate(
            "[", "]", ": ",
            Style.EMPTY.withColor(ChatFormatting.GOLD),
            Style.EMPTY.withColor(ChatFormatting.GRAY),
            Style.EMPTY.withColor(ChatFormatting.GOLD),
            Style.EMPTY);

    private final String openBracket;
    private final String closeBracket;
    private final String separator;
    private final Style bracketStyle;
    private final Style nameStyle;
    private final Style separatorStyle;
    private final Style messageStyle;

    private ChatTemplate(String openBracket, String closeBracket, String separator,
                          Style bracketStyle, Style nameStyle, Style separatorStyle, Style messageStyle) {
        this.openBracket = openBracket;
        this.closeBracket = closeBracket;
        this.separator = separator;
        this.bracketStyle = bracketStyle;
        this.nameStyle = nameStyle;
        this.separatorStyle = separatorStyle;
        this.messageStyle = messageStyle;
    }

    public ChatTemplate withBrackets(String open, String close) {
        return new ChatTemplate(open, close, separator, bracketStyle, nameStyle, separatorStyle, messageStyle);
    }

    public ChatTemplate withSeparator(String separator) {
        return new ChatTemplate(openBracket, closeBracket, separator, bracketStyle, nameStyle, separatorStyle, messageStyle);
    }

    public ChatTemplate withBracketStyle(Style style) {
        return new ChatTemplate(openBracket, closeBracket, separator, style, nameStyle, separatorStyle, messageStyle);
    }

    public ChatTemplate withNameStyle(Style style) {
        return new ChatTemplate(openBracket, closeBracket, separator, bracketStyle, style, separatorStyle, messageStyle);
    }

    public ChatTemplate withSeparatorStyle(Style style) {
        return new ChatTemplate(openBracket, closeBracket, separator, bracketStyle, nameStyle, style, messageStyle);
    }

    public ChatTemplate withMessageStyle(Style style) {
        return new ChatTemplate(openBracket, closeBracket, separator, bracketStyle, nameStyle, separatorStyle, style);
    }

    MutableComponent render(String channelName, LogLevel level, Component message) {
        Style resolvedMessageStyle = messageStyle.getColor() != null
                ? messageStyle
                : messageStyle.withColor(level.color());

        return Component.empty()
                .append(Component.literal(openBracket).withStyle(bracketStyle))
                .append(Component.literal(channelName).withStyle(nameStyle))
                .append(Component.literal(closeBracket).withStyle(bracketStyle))
                .append(Component.literal(separator).withStyle(separatorStyle))
                .append(message.copy().withStyle(message.getStyle().applyTo(resolvedMessageStyle)));
    }
}

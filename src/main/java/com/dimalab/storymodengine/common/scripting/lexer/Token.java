package com.dimalab.storymodengine.common.scripting.lexer;

import com.dimalab.storymodengine.common.scripting.ast.SourcePos;

public record Token(TokenType type, String text, Object value, SourcePos pos) {

    public boolean isIdent(String keyword) {
        return type == TokenType.IDENT && text.equals(keyword);
    }
}

package com.dimalab.storymodengine.common.scripting.lexer;

public enum TokenType {
    IDENT,
    STRING,
    INT,
    DOUBLE,
    DURATION,
    LBRACE, RBRACE,
    LPAREN, RPAREN,
    COLON,
    AT,
    EQ, PLUS_EQ, MINUS_EQ, MINUS,
    PLUS, STAR, SLASH, PERCENT, COMMA, DOT,
    EQEQ, NEQ, GT, LT, GTE, LTE,
    AND, OR, NOT,
    EOF
}

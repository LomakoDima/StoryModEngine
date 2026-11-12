package com.dimalab.storymodengine.common.scripting.ast;

public sealed interface ExprNode extends SmeNode
        permits LiteralExprNode, VarRefExprNode, UnaryExprNode, BinaryExprNode, RefExprNode,
        ArithExprNode, CallExprNode, MemberExprNode, InterpExprNode {
}

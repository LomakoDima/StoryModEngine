package com.dimalab.storymodengine.common.scripting.ast;

public sealed interface StmtNode extends SmeNode
        permits SetStmtNode, VarDeclNode, IfStmtNode, WaitStmtNode, WaitEventStmtNode, JumpStmtNode,
        CallStmtNode, ReturnStmtNode, EndStmtNode, ActionCallStmtNode, StartQuestStmtNode,
        PlayCinematicStmtNode, StartDialogueStmtNode, RaycastIfStmtNode,
        LetStmtNode, WhileStmtNode, RepeatStmtNode, WaitUntilStmtNode, ExprStmtNode {
}

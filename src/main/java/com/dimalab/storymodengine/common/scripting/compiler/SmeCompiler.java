package com.dimalab.storymodengine.common.scripting.compiler;

import com.dimalab.storymodengine.common.dialogue.registry.DialogueRegistry;
import com.dimalab.storymodengine.common.entity.npc.NpcDefinitionRegistry;
import com.dimalab.storymodengine.common.flow.registry.FlowRegistry;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.quest.QuestRegistry;
import com.dimalab.storymodengine.common.scripting.ast.*;
import com.dimalab.storymodengine.common.scripting.registry.ScriptingRegistryFacade;
import com.dimalab.storymodengine.common.shop.ShopDefinitionRegistry;
import com.dimalab.storymodengine.common.container.ContainerDefinition;
import com.dimalab.storymodengine.common.container.ContainerDefinitionRegistry;
import com.dimalab.storymodengine.common.container.TradeDefinitionRegistry;
import com.dimalab.storymodengine.common.trigger.Trigger;
import com.dimalab.storymodengine.common.trigger.TriggerRegistry;
import com.dimalab.storymodengine.common.trigger.TriggerSystem;

import java.util.Map;

public final class SmeCompiler {

    private SmeCompiler() {
    }

    public static void compile(String file, StoryNode story, Map<String, SmeValueType> varTypes) {
        CompileContext ctx = new CompileContext(file, story, varTypes);
        com.dimalab.storymodengine.common.scripting.api.SmeText.declare(varTypes);
        DialogueCompiler dialogueCompiler = new DialogueCompiler(ctx);

        for (SmeNode decl : story.declarations()) {
            if (decl instanceof VarDeclNode) {
            } else if (decl instanceof DialogueDeclNode d) {
                DialogueRegistry.register(dialogueCompiler.compile(d));
            } else if (decl instanceof QuestDeclNode q) {
                QuestRegistry.register(SmeQuestCompiler.compile(q));
            } else if (decl instanceof TriggerDeclNode t) {
                Trigger trigger = TriggerCompiler.compile(t, ctx);
                TriggerRegistry.register(trigger);
                TriggerSystem.arm(trigger);
            } else if (decl instanceof SequenceDeclNode s && s.id() != null) {
                var flow = new SequenceCompiler(ctx).compile(s.body());
                FlowRegistry.register(ScriptingRegistryFacade.storyId(s.id()), flow);
            } else if (decl instanceof NpcDeclNode n && SmeNpcCompiler.isLogicOnly(n)) {
                SmeNpcCompiler.compileLogic(n, ctx);
            } else if (decl instanceof NpcDeclNode n) {
                NpcDefinitionRegistry.register(SmeNpcCompiler.compile(n, ctx));
            } else if (decl instanceof ShopDeclNode s) {
                ShopDefinitionRegistry.register(SmeShopCompiler.compile(s));
            } else if (decl instanceof ContainerDeclNode c) {
                ContainerDefinitionRegistry.register(new ContainerDefinition(c.name(), c.title() != null ? c.title() : c.name(), c.rows(), c.perPlayer()));
            } else if (decl instanceof ItemDeclNode i) {
                SmeItemCompiler.compile(i, ctx);
            } else if (decl instanceof TradeDeclNode t) {
                TradeDefinitionRegistry.register(SmeTradeCompiler.compile(t));
            } else if (decl instanceof IncludeNode inc) {
                EngineLog.channel("SME").warn("[{}] 'include \"{}\"' is not yet implemented — declaration ignored", file, inc.relativeFilePath());
            }
        }
    }
}

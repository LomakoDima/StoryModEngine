package com.dimalab.storymodengine.common.scripting.validation;

import com.dimalab.storymodengine.common.scripting.ast.*;
import com.dimalab.storymodengine.common.scripting.registry.ScriptingRegistryFacade;
import com.dimalab.storymodengine.common.scripting.registry.SmeSourceRegistry;
import net.minecraft.resources.ResourceLocation;

import java.util.HashSet;
import java.util.Set;

public final class DuplicateIdPass {

    private DuplicateIdPass() {
    }

    public static void run(ValidationContext ctx, SeenInFile seenInFile) {
        for (SmeNode decl : ctx.story().declarations()) {
            if (decl instanceof DialogueDeclNode d) {
                check(ctx, "dialogue", d.id(), d.pos(), seenInFile.dialogue);
            } else if (decl instanceof QuestDeclNode q) {
                check(ctx, "quest", q.id(), q.pos(), seenInFile.quest);
            } else if (decl instanceof TriggerDeclNode t) {
                check(ctx, "trigger", t.id(), t.pos(), seenInFile.trigger);
            } else if (decl instanceof SequenceDeclNode s && s.id() != null) {
                check(ctx, "sequence", s.id(), s.pos(), seenInFile.sequence);
            } else if (decl instanceof ItemDeclNode i) {
                check(ctx, "item", i.id(), i.pos(), seenInFile.item);
            }
        }
    }

    private static void check(ValidationContext ctx, String kind, String id, SourcePos pos, Set<String> seenInThisFile) {
        if (!seenInThisFile.add(id)) {
            ctx.error(pos, "SME200", "Duplicate " + kind + " id '" + id + "' — already declared earlier in this file");
            return;
        }
        ResourceLocation rl = ScriptingRegistryFacade.storyId(id);
        String owner = SmeSourceRegistry.ownerFile(kind, rl);
        if (owner != null && !owner.equals(ctx.file())) {
            ctx.error(pos, "SME201", "Duplicate " + kind + " id '" + id + "' — already declared in " + owner);
        }
    }

    public static final class SeenInFile {
        private final Set<String> dialogue = new HashSet<>();
        private final Set<String> quest = new HashSet<>();
        private final Set<String> trigger = new HashSet<>();
        private final Set<String> sequence = new HashSet<>();
        private final Set<String> item = new HashSet<>();
    }
}

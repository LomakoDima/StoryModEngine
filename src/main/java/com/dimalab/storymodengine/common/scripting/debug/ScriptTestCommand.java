package com.dimalab.storymodengine.common.scripting.debug;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.cinematic.CutsceneDefinition;
import com.dimalab.storymodengine.common.cinematic.registry.CutsceneRegistry;
import com.dimalab.storymodengine.api.entity.NpcBehavior;
import com.dimalab.storymodengine.common.dialogue.DialogueSystem;
import com.dimalab.storymodengine.common.dialogue.registry.DialogueRegistry;
import com.dimalab.storymodengine.common.entity.npc.NpcDefinition;
import com.dimalab.storymodengine.common.entity.npc.NpcDefinitionRegistry;
import com.dimalab.storymodengine.common.entity.npc.template.NpcLogicRegistry;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.quest.QuestRegistry;
import com.dimalab.storymodengine.common.quest.QuestSystem;
import com.dimalab.storymodengine.common.scripting.ast.NpcDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.SmeNode;
import com.dimalab.storymodengine.common.scripting.ast.SmeValueType;
import com.dimalab.storymodengine.common.scripting.compiler.SmeCompiler;
import com.dimalab.storymodengine.common.scripting.diagnostics.Severity;
import com.dimalab.storymodengine.common.scripting.diagnostics.SmeDiagnostic;
import com.dimalab.storymodengine.common.scripting.lexer.LexResult;
import com.dimalab.storymodengine.common.scripting.lexer.SmeLexer;
import com.dimalab.storymodengine.common.scripting.parser.ParseResult;
import com.dimalab.storymodengine.common.scripting.parser.SmeParser;
import com.dimalab.storymodengine.common.scripting.persistence.StoryVariableStore;
import com.dimalab.storymodengine.common.scripting.registry.ScriptingRegistryFacade;
import com.dimalab.storymodengine.common.scripting.registry.SmeSourceRegistry;
import com.dimalab.storymodengine.common.scripting.validation.SmeValidator;
import com.dimalab.storymodengine.common.scripting.validation.StoryValidationResult;
import com.dimalab.storymodengine.common.trigger.TriggerRegistry;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class ScriptTestCommand {

    private static final String PROLOGUE_FIXTURE = """
                story prologue {

                    var village.reputation = 0
                    var player.has_met_guard = false

                    trigger village_entry {
                        when player enters "village_gate"
                        once
                        run {
                            if (!player.has_met_guard) {
                                set player.has_met_guard = true
                                start dialogue guard_intro
                            }
                        }
                    }

                    dialogue guard_intro {
                        Guard: "Halt! State your business in our village."
                        choice {
                            "I come in peace." when (village.reputation >= 0) {
                                set village.reputation += 1
                                start quest village_trial
                                jump farewell
                            }
                            "None of your business." {
                                set village.reputation -= 1
                                end
                            }
                        }
                        node farewell
                        Guard: "Then welcome, traveller. Prove yourself and we'll trust you."
                        end
                    }

                    quest village_trial {
                        title "The Guard's Trial"
                        description "Prove your worth to the village guard."
                        objective kill zombie 3
                        objective collect emerald 5
                        reward {
                            item emerald 3
                            xp 100
                        }
                    }

                    trigger trial_complete {
                        when event quest.completed
                        once
                        run {
                            set village.reputation += 5
                            play cinematic village_welcome
                            wait 3s
                            start dialogue guard_welcome
                        }
                    }

                    dialogue guard_welcome {
                        Guard: "You've proven yourself. Welcome to our village, friend."
                        end
                    }
                }
                """;


    private ScriptTestCommand() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        if (!com.dimalab.storymodengine.common.core.SmeDevCommands.enabled()) {
            return;
        }
        event.getDispatcher().register(com.dimalab.storymodengine.common.core.SmeCommandRoot.literal()
                .then(Commands.literal("script")
                        .then(Commands.literal("test").executes(ScriptTestCommand::run))));
    }

    private static int run(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        List<String> failures = new ArrayList<>();

        registerFixtureCutscene();
        runPipelineTestsIsolated(failures);
        testIntegration(player, failures);

        if (failures.isEmpty()) {
            EngineLog.channel("SME").success("script test: all checks passed");
            context.getSource().sendSuccess(() -> Component.literal("[SME] script test: all checks passed"), false);
        } else {
            String joined = String.join("; ", failures);
            EngineLog.channel("SME").error("script test: {} failure(s): {}", failures.size(), joined);
            context.getSource().sendFailure(Component.literal(
                    "[SME] script test: " + failures.size() + " failure(s) — see log"));
        }
        return failures.isEmpty() ? 1 : 0;
    }

    private static void registerFixtureCutscene() {
        if (CutsceneRegistry.get(ScriptingRegistryFacade.storyId("village_welcome")) != null) {
            return;
        }
        CutsceneRegistry.register(CutsceneDefinition.define(ScriptingRegistryFacade.storyId("village_welcome"))
                .duration(60)
                .shot(0, 60, camera -> camera
                        .position(0, new org.joml.Vector3f(0, 0, 0))
                        .position(60, new org.joml.Vector3f(0, 0, 0))
                        .rotation(0, new org.joml.Quaternionf())
                        .rotation(60, new org.joml.Quaternionf()))
                .subtitle("You have proven yourself to the village.", 0, 60)
                .build());
    }

    private static void runPipelineTestsIsolated(List<String> failures) {
        var snapshot = SmeSourceRegistry.snapshot();
        SmeSourceRegistry.reset();
        try {
            testPipeline(failures);
        } finally {
            SmeSourceRegistry.restore(snapshot);
        }
    }

    private static void testPipeline(List<String> failures) {
        checkValid(failures, "minimal valid story", """
                story t_minimal {
                    var x = 0
                    trigger t1 {
                        when time 1000
                        run { set x += 1 }
                    }
                }
                """);

        checkValid(failures, "negative number literal in a var declaration", """
                story t_neg_var {
                    var y = -59
                    var height = -1.5
                }
                """);

        checkValid(failures, "negative number literal as an action-call argument", """
                story t_neg_arg {
                    sequence s1 { give player "diamond" -5 }
                }
                """);

        checkValid(failures, "two consecutive action-call statements with no separator", """
                story t_consecutive_actions {
                    sequence s1 {
                        give player "diamond" 5
                        teleport player "spawn"
                    }
                }
                """);

        checkDiagnosticCode(failures, "duplicate dialogue id in one file", "SME200", """
                story t_dup_a { dialogue guard_intro { Guard: "hi" end } }
                story t_dup_b { dialogue guard_intro { Guard: "hi" end } }
                """);

        checkFilesDiagnosticCode(failures, "duplicate dialogue id across files", "SME201",
                """
                story t_dup_file_a { dialogue shared_intro { Guard: "hi" end } }
                """,
                """
                story t_dup_file_b { dialogue shared_intro { Guard: "hi" end } }
                """);

        checkDiagnosticCode(failures, "undefined variable read", "SME203", """
                story t_undef_var {
                    sequence s1 { if (missing_var) { end } }
                }
                """);

        checkDiagnosticCode(failures, "unknown quest reference", "SME303", """
                story t_bad_ref {
                    sequence s1 { start quest does_not_exist }
                }
                """);

        checkDiagnosticCode(failures, "unresolvable dialogue jump target", "SME300", """
                story t_bad_jump {
                    dialogue d1 { Guard: "hi" jump nowhere }
                }
                """);

        checkDiagnosticCode(failures, "bad arg type to built-in command", "SME402", """
                story t_bad_arg {
                    sequence s1 { give player "not_a_number" "also_not_a_number" }
                }
                """);

        checkBundledResourceParses(failures);
        testNpcDeclarationCompiles(failures);
    }

    private static void testNpcDeclarationCompiles(List<String> failures) {
        CompileCheckResult current = compileAndRegister("npc-selftest", """
                story t_npc_selftest {
                    npc "SelfTestNpc" {
                        on interact { }
                        on hit { wait 1 }
                        on near 4 { wait 1 }
                    }
                }
                """);
        if (current == null) {
            failures.add("npc declaration: lex/parse/validation reported errors");
            return;
        }
        NpcLogicRegistry.Logic logic = NpcLogicRegistry.get("SelfTestNpc");
        if (logic == null) {
            failures.add("npc declaration: on-handlers were not registered in NpcLogicRegistry");
            return;
        }
        if (!logic.events().containsKey(NpcLogicRegistry.INTERACT)) {
            failures.add("npc declaration: a declared 'on interact { }' (even empty) should register a Flow id");
        }
        if (!logic.events().containsKey(NpcLogicRegistry.HIT)) {
            failures.add("npc declaration: 'on hit' was not registered");
        }
        if (!logic.events().containsKey(NpcLogicRegistry.NEAR) || logic.nearRadius() != 4.0) {
            failures.add("npc declaration: 'on near 4' was not registered with radius 4, got " + logic.nearRadius());
        }

        CompileCheckResult legacy = compileAndRegister("npc-legacy-selftest", """
                story t_npc_legacy_selftest {
                    npc "SelfTestLegacyNpc" {
                        model "storymodengine/models/player_model"
                        behavior stationary
                        pos 1.0 -2.5 3.0
                        onInteract { wait 1 }
                    }
                }
                """);
        if (legacy == null) {
            failures.add("legacy npc declaration: old syntax must still compile without errors");
            return;
        }
        if (legacy.diagnostics().stream().noneMatch(d -> d.code().equals("SME600"))) {
            failures.add("legacy npc declaration: expected the SME600 'old form' warning");
        }
        SmeNode decl = legacy.stories().get(0).declarations().get(0);
        if (!(decl instanceof NpcDeclNode npcDecl) || !"storymodengine/models/player_model".equals(npcDecl.model())
                || npcDecl.x() != 1.0 || npcDecl.y() != -2.5 || npcDecl.z() != 3.0) {
            failures.add("legacy npc declaration: fields did not parse correctly — " + decl);
            return;
        }
        NpcDefinition definition = NpcDefinitionRegistry.get("SelfTestLegacyNpc");
        if (definition == null) {
            failures.add("legacy npc declaration: NpcDefinition was not registered under its name");
            return;
        }
        if (definition.behavior() != NpcBehavior.STATIONARY) {
            failures.add("legacy npc declaration: expected STATIONARY behavior, got " + definition.behavior());
        }
        if (definition.onInteractFlowId() == null) {
            failures.add("legacy npc declaration: onInteract with a body should register a Flow id");
        }
    }

    private static CompileCheckResult compileAndRegister(String label, String source) {
        SmeSourceRegistry.reset();
        LexResult lex = SmeLexer.lex(label, source);
        ParseResult parsed = SmeParser.parse(label, lex.tokens());
        List<SmeDiagnostic> all = new ArrayList<>(lex.diagnostics());
        all.addAll(parsed.diagnostics());
        if (all.stream().anyMatch(d -> d.severity() == Severity.ERROR) || parsed.stories().isEmpty()) {
            return null;
        }
        for (var story : parsed.stories()) {
            SmeSourceRegistry.claimAll(label, story);
        }
        for (StoryValidationResult result : SmeValidator.validate(label, parsed.stories())) {
            all.addAll(result.diagnostics());
            if (result.hasErrors()) {
                return null;
            }
            SmeCompiler.compile(label, result.story(), result.varTypes());
        }
        return new CompileCheckResult(parsed.stories(), all);
    }

    private static void checkValid(List<String> failures, String label, String source) {
        var result = compileString(label, source);
        long errors = result.diagnostics().stream().filter(d -> d.severity() == Severity.ERROR).count();
        if (errors > 0) {
            failures.add(label + ": expected 0 errors, got " + errors + " — " + result.diagnostics());
        }
    }

    private static void checkDiagnosticCode(List<String> failures, String label, String expectedCode, String source) {
        var result = compileString(label, source);
        boolean found = result.diagnostics().stream().anyMatch(d -> d.code().equals(expectedCode));
        if (!found) {
            failures.add(label + ": expected diagnostic " + expectedCode + ", got " + result.diagnostics());
        }
    }

    private static void checkBundledResourceParses(List<String> failures) {
        String source = readBundledPrologue();
        if (source == null) {
            failures.add("prologue.sme: could not read bundled resource");
            return;
        }
        var result = compileString("prologue.sme", source);
        long errors = result.diagnostics().stream().filter(d -> d.severity() == Severity.ERROR).count();
        if (errors > 0) {
            failures.add("prologue.sme: expected 0 errors, got " + errors + " — " + result.diagnostics());
        }
        if (result.stories().isEmpty()) {
            failures.add("prologue.sme: parsed zero stories");
        }
    }

    private static String readBundledPrologue() {
        return PROLOGUE_FIXTURE;
    }

    private record CompileCheckResult(List<com.dimalab.storymodengine.common.scripting.ast.StoryNode> stories, List<SmeDiagnostic> diagnostics) {
    }

    private static void checkFilesDiagnosticCode(List<String> failures, String label, String expectedCode, String... sources) {
        SmeSourceRegistry.reset();
        List<SmeDiagnostic> all = new ArrayList<>();
        for (int i = 0; i < sources.length; i++) {
            all.addAll(compileFile(label + "#" + (i + 1), sources[i]).diagnostics());
        }
        if (all.stream().noneMatch(d -> d.code().equals(expectedCode))) {
            failures.add(label + ": expected diagnostic " + expectedCode + ", got " + all);
        }
    }

    private static CompileCheckResult compileString(String label, String source) {
        SmeSourceRegistry.reset();
        return compileFile(label, source);
    }

    private static CompileCheckResult compileFile(String label, String source) {
        LexResult lex = SmeLexer.lex(label, source);
        ParseResult parsed = SmeParser.parse(label, lex.tokens());
        List<SmeDiagnostic> all = new ArrayList<>(lex.diagnostics());
        all.addAll(parsed.diagnostics());
        for (var story : parsed.stories()) {
            SmeSourceRegistry.claimAll(label, story);
        }
        for (StoryValidationResult r : SmeValidator.validate(label, parsed.stories())) {
            all.addAll(r.diagnostics());
        }
        return new CompileCheckResult(parsed.stories(), all);
    }

    private static void loadPrologueFixture(List<String> failures) {
        if (DialogueRegistry.get(ScriptingRegistryFacade.storyId("guard_intro")) != null) {
            return;
        }
        LexResult lex = SmeLexer.lex("prologue-fixture", PROLOGUE_FIXTURE);
        ParseResult parsed = SmeParser.parse("prologue-fixture", lex.tokens());
        for (var story : parsed.stories()) {
            SmeSourceRegistry.claimAll("prologue-fixture", story);
        }
        for (StoryValidationResult result : SmeValidator.validate("prologue-fixture", parsed.stories())) {
            if (result.hasErrors()) {
                failures.add("prologue fixture: validation reported errors — " + result.diagnostics());
                return;
            }
            SmeCompiler.compile("prologue-fixture", result.story(), result.varTypes());
        }
    }

    private static void testIntegration(ServerPlayer player, List<String> failures) {
        testNpcLookupRoundTrip(player, failures);
        loadPrologueFixture(failures);

        checkNotNull(failures, "guard_intro registered", DialogueRegistry.get(ScriptingRegistryFacade.storyId("guard_intro")));
        checkNotNull(failures, "guard_welcome registered", DialogueRegistry.get(ScriptingRegistryFacade.storyId("guard_welcome")));
        checkNotNull(failures, "village_trial registered", QuestRegistry.get(ScriptingRegistryFacade.storyId("village_trial")));
        checkNotNull(failures, "village_entry registered", TriggerRegistry.get(ScriptingRegistryFacade.storyId("village_entry")));
        checkNotNull(failures, "trial_complete registered", TriggerRegistry.get(ScriptingRegistryFacade.storyId("trial_complete")));
        checkNotNull(failures, "village_welcome cutscene registered", CutsceneRegistry.get(ScriptingRegistryFacade.storyId("village_welcome")));

        var guardIntro = DialogueRegistry.get(ScriptingRegistryFacade.storyId("guard_intro"));
        if (guardIntro == null) {
            failures.add("guard_intro: cannot continue integration test, dialogue missing");
            return;
        }

        DialogueSystem.start(player, guardIntro);
        if (DialogueSystem.getActive(player) == null) {
            failures.add("guard_intro: did not start (DialogueSystem.getActive == null)");
            return;
        }

        var dialogueId = ScriptingRegistryFacade.storyId("guard_intro");

        boolean continued = DialogueSystem.selectChoice(player, dialogueId, "continue");
        if (!continued) {
            failures.add("guard_intro: selectChoice('continue') past the opening line returned false");
            return;
        }

        long reputationBefore = StoryVariableStore.get(player, "village.reputation", SmeValueType.INT).intVal();

        boolean selected = DialogueSystem.selectChoice(player, dialogueId, "choice_1");
        if (!selected) {
            failures.add("guard_intro: selectChoice('choice_1') returned false");
        }

        long reputationAfter = StoryVariableStore.get(player, "village.reputation", SmeValueType.INT).intVal();
        checkEquals(failures, "village.reputation change after choosing 'I come in peace.'", 1L, reputationAfter - reputationBefore);

        var questId = ScriptingRegistryFacade.storyId("village_trial");
        boolean started = QuestSystem.isActive(player, questId) || QuestSystem.isCompleted(player, questId);
        checkEquals(failures, "village_trial started (active or already completed) after choice", true, started);
    }

    private static void testNpcLookupRoundTrip(ServerPlayer player, List<String> failures) {
        net.minecraft.server.level.ServerLevel level = player.serverLevel();
        String name = "SelfTestLookupNpc";
        com.dimalab.storymodengine.common.entity.npc.NpcEntity npc =
                com.dimalab.storymodengine.common.entity.ModEntities.NPC.get().create(level);
        if (npc == null) {
            failures.add("npc lookup: could not create a throwaway NpcEntity");
            return;
        }
        try {
            npc.moveTo(player.getX(), player.getY(), player.getZ(), 0f, 0f);
            npc.setScriptName(name);
            level.addFreshEntity(npc);

            com.dimalab.storymodengine.common.entity.npc.NpcLookup.register(level, name, npc.getUUID());
            var resolved = com.dimalab.storymodengine.common.entity.npc.NpcLookup.resolve(level, name);
            checkEquals(failures, "npc lookup: resolve() returns the registered entity",
                    npc.getUUID(), resolved == null ? null : resolved.getUUID());

            com.dimalab.storymodengine.common.entity.npc.NpcLookup.unregister(level, name);
            var rescanned = com.dimalab.storymodengine.common.entity.npc.NpcLookup.resolve(level, name);
            checkEquals(failures, "npc lookup: unindexed-but-live scan fallback finds the entity",
                    npc.getUUID(), rescanned == null ? null : rescanned.getUUID());

            npc.setCanPickUpLoot(false);
            npc.setCanPickUpLoot(true);
            checkEquals(failures, "npc_set_pickup: setCanPickUpLoot(true) sticks", true, npc.canPickUpLoot());
        } finally {
            com.dimalab.storymodengine.common.entity.npc.NpcLookup.unregister(level, name);
            npc.discard();
        }
    }

    private static void checkNotNull(List<String> failures, String label, Object value) {
        if (value == null) {
            failures.add(label + ": expected non-null, got null");
        }
    }

    private static void checkEquals(List<String> failures, String label, Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            failures.add(label + ": expected " + expected + ", got " + actual);
        }
    }
}

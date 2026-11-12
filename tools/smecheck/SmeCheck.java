import com.dimalab.storymodengine.api.scripting.annotation.StoryCommand;
import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.flow.node.Node;
import com.dimalab.storymodengine.common.flow.node.NodeState;
import com.dimalab.storymodengine.common.scripting.api.SmeApi;
import com.dimalab.storymodengine.common.scripting.api.SmeBuiltins;
import com.dimalab.storymodengine.common.scripting.api.SmeContext;
import com.dimalab.storymodengine.common.scripting.api.SmeText;
import com.dimalab.storymodengine.common.scripting.api.SmeValues;
import com.dimalab.storymodengine.common.scripting.ast.SmeValueType;
import com.dimalab.storymodengine.common.scripting.ast.StmtNode;
import com.dimalab.storymodengine.common.scripting.ast.StoryNode;
import com.dimalab.storymodengine.common.scripting.command.StoryCommandRegistry;
import com.dimalab.storymodengine.common.scripting.compiler.CompileContext;
import com.dimalab.storymodengine.common.scripting.compiler.EffectCompiler;
import com.dimalab.storymodengine.common.scripting.compiler.SequenceCompiler;
import com.dimalab.storymodengine.common.scripting.compiler.SmeCompiler;
import com.dimalab.storymodengine.common.scripting.diagnostics.Severity;
import com.dimalab.storymodengine.common.scripting.diagnostics.SmeDiagnostic;
import com.dimalab.storymodengine.common.scripting.lexer.LexResult;
import com.dimalab.storymodengine.common.scripting.lexer.SmeLexer;
import com.dimalab.storymodengine.common.scripting.parser.ParseResult;
import com.dimalab.storymodengine.common.scripting.parser.SmeParser;
import com.dimalab.storymodengine.common.scripting.registry.SmeSourceRegistry;
import com.dimalab.storymodengine.common.scripting.validation.SmeValidator;
import com.dimalab.storymodengine.common.scripting.validation.StoryValidationResult;
import net.minecraft.resources.ResourceLocation;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public class SmeCheck {

    static final Path ROOT = Path.of(System.getProperty("sme.root", "../.."));
    static int checks = 0;
    static int failures = 0;

    static final String[] COMMAND_OWNERS = {
            "com.dimalab.storymodengine.common.actor.ActorStoryCommands",
            "com.dimalab.storymodengine.common.container.ContainerStoryCommands",
            "com.dimalab.storymodengine.common.entity.behavior.GenericBehaviorCommands",
            "com.dimalab.storymodengine.common.entity.data.EntityDataCommands",
            "com.dimalab.storymodengine.common.entity.npc.NpcScriptCommands",
            "com.dimalab.storymodengine.common.entity.search.EntitySearchCommands",
            "com.dimalab.storymodengine.common.flow.wait.PersistentWaitCommands",
            "com.dimalab.storymodengine.common.model.attachment.MaterialCommands",
            "com.dimalab.storymodengine.common.scripting.command.BuiltinStoryCommands",
            "com.dimalab.storymodengine.common.scripting.command.ItemStoryCommands",
            "com.dimalab.storymodengine.common.shop.ShopStoryCommands",
            "com.dimalab.storymodengine.common.ui.timer.TimerStoryCommands",
            "com.dimalab.storymodengine.common.ui.UiStoryCommands",
            "com.dimalab.storymodengine.common.vfx.VfxStoryCommands",
    };

    static void check(boolean ok, String message) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL " + message);
        }
    }

    static void same(Object expected, Object actual, String message) {
        check(String.valueOf(expected).equals(String.valueOf(actual)), message + " — expected " + expected + ", got " + actual);
    }

    public static void main(String[] args) throws Exception {
        bootstrap();
        expressions();
        statements();
        flows();
        newSyntax();
        legacy();
        negatives();
        texts();
        edits();
        api();
        System.out.println("SmeCheck: " + (checks - failures) + "/" + checks + " passed");
        if (failures > 0) System.exit(1);
    }

    static void bootstrap() {
        int commands = 0;
        for (String owner : COMMAND_OWNERS) {
            try {
                Class<?> type = Class.forName(owner, false, SmeCheck.class.getClassLoader());
                for (Method method : type.getDeclaredMethods()) {
                    StoryCommand annotation = method.getAnnotation(StoryCommand.class);
                    if (annotation != null) {
                        StoryCommandRegistry.register(annotation.value(), method);
                        commands++;
                    }
                }
            } catch (Throwable t) {
                System.out.println("NOTE command owner " + owner + " not loadable offline: " + t);
            }
        }
        SmeBuiltins.bootstrap();
        check(commands > 60, "story commands registered offline: " + commands);
    }

    static FlowContext context() {
        return new FlowContext(null, new ResourceLocation("storymodengine", "check"));
    }

    static List<StmtNode> statementsOf(String source) {
        LexResult lex = SmeLexer.lex("check", source);
        check(lex.diagnostics().isEmpty(), "lex clean: " + source + " " + lex.diagnostics());
        var parsed = SmeParser.parseStatements("check", lex.tokens());
        check(parsed.diagnostics().isEmpty(), "parse clean: " + source + " " + parsed.diagnostics());
        return parsed.statements();
    }

    static Object eval(String expression) {
        FlowContext fc = context();
        run(fc, "let r = " + expression);
        return SmeContext.local(fc, "r");
    }

    static void run(FlowContext fc, String source) {
        new EffectCompiler(new CompileContext("check", null, Map.of())).compile(statementsOf(source)).accept(fc);
    }

    static void expressions() {
        same(7L, eval("1 + 2 * 3"), "precedence * over +");
        same(9L, eval("(1 + 2) * 3"), "parentheses");
        same(3.5, eval("7 / 2"), "inexact division gives a fraction");
        same(4L, eval("8 / 2"), "exact division stays whole");
        same(2L, eval("-3 + 5"), "leading minus");
        same(2L, eval("10 % 4"), "modulo");
        same(0L, eval("2 - 1 - 1"), "left associativity");
        same(-5L, eval("-(2 + 3)"), "negated group");
        same("a1", eval("\"a\" + 1"), "text + number");
        same(true, eval("1 < 2 and not (3 > 4)"), "and / not words");
        same(true, eval("1 > 2 || 2 >= 2"), "symbolic or");
        same(false, eval("!(1 == 1)"), "symbolic not");
        same(40L, eval("2s"), "duration literal is ticks");
        same("3", SmeValues.text(eval("max(1, 3)")), "global function");
        same(2L, eval("floor(2.9)"), "floor");
        same(0L, eval("5 / 0"), "division by zero is 0, not a crash");
        same("1 2 3", SmeValues.text(eval("pos(1, 2, 3)")), "pos value");
        same(2.0, eval("pos(1, 2, 3).y"), "property after call");
        same(5.0, eval("distance(pos(0, 0, 0), pos(3, 4, 0))"), "distance");
        same(13.0, eval("pos(1, 2, 3).offset(0, 10, 0).y + 1"), "method chain");

        FlowContext fc = context();
        run(fc, "let n = 3\nlet who = \"Стив\"\nlet line = \"У {who} {n} монет и {n * 2} очков\"");
        same("У Стив 3 монет и 6 очков", SmeContext.local(fc, "line"), "interpolation");
        run(fc, "let raw = \"json \\{n\\} stays\"");
        same("json {n} stays", SmeContext.local(fc, "raw"), "escaped braces stay literal");
        run(fc, "let odd = \"{} { } {Damage:1} {a b}\"");
        same("{} { } {Damage:1} {a b}", SmeContext.local(fc, "odd"), "non-expression braces stay literal");
    }

    static void statements() {
        FlowContext fc = context();
        run(fc, "let i = 0\nlet s = 0\nwhile i < 5 {\n s += i\n i += 1\n}");
        same(10L, SmeContext.local(fc, "s"), "while loop sum");
        run(fc, "let c = 0\nrepeat 4 { c += 2 }");
        same(8L, SmeContext.local(fc, "c"), "repeat");
        run(fc, "let g = 7\nlet k = \"\"\nif g > 10 { k = \"big\" } else if g > 5 { k = \"mid\" } else { k = \"small\" }");
        same("mid", SmeContext.local(fc, "k"), "if / else if / else without parentheses");
        run(fc, "let h = 0\nif (1 == 1) { h = 1 } elseif (2 == 2) { h = 2 }");
        same(1L, SmeContext.local(fc, "h"), "old if (…) elseif form");
        run(fc, "let spin = 0\nwhile true { spin += 1 }");
        check(SmeValues.toLong(SmeContext.local(fc, "spin")) <= 10001, "endless sync loop is cut off");
    }

    static NodeState tickFlow(String source, FlowContext fc, int ticks) {
        Flow flow = new SequenceCompiler(new CompileContext("check", null, Map.of())).compile(statementsOf(source));
        Node node = flow.instantiate();
        node.start(fc);
        for (int i = 0; i < ticks && node.state() == NodeState.RUNNING; i++) {
            node.tick(fc);
        }
        return node.state();
    }

    static void flows() {
        FlowContext fc = context();
        NodeState state = tickFlow("let n = 0\nwhile n < 3 {\n n += 1\n wait 2\n}", fc, 3);
        check(state == NodeState.RUNNING, "loop with wait is still running after 3 ticks: " + state);
        fc = context();
        state = tickFlow("let n = 0\nwhile n < 3 {\n n += 1\n wait 2\n}", fc, 40);
        check(state == NodeState.COMPLETED, "loop with wait completes: " + state);
        same(3L, SmeContext.local(fc, "n"), "loop with wait ran 3 times");

        fc = context();
        state = tickFlow("let n = 0\nrepeat 5 { n += 1 }\nwait until n == 5\nlet done = true", fc, 40);
        check(state == NodeState.COMPLETED, "repeat + wait until completes: " + state);
        same(true, SmeContext.local(fc, "done"), "statement after wait until ran");

        fc = context();
        state = tickFlow("while true { }", fc, 3);
        check(state == NodeState.FAILED, "endless flow loop fails instead of freezing: " + state);

        fc = context();
        state = tickFlow("let flag = false\nwait until flag\nlet after = 1", fc, 10);
        check(state == NodeState.RUNNING, "wait until holds while false: " + state);

        fc = context();
        state = tickFlow("await max(1, 2)\nlet after = 1", fc, 3);
        check(state == NodeState.COMPLETED, "await on an instant call does not hang: " + state);
    }

    record Report(List<SmeDiagnostic> errors, List<SmeDiagnostic> warnings, List<StoryValidationResult> results, String file) {
        boolean hasError(String code) {
            return errors.stream().anyMatch(d -> d.code().equals(code));
        }

        boolean hasWarning(String code) {
            return warnings.stream().anyMatch(d -> d.code().equals(code));
        }
    }

    static Report analyze(String file, String source) {
        List<SmeDiagnostic> all = new ArrayList<>();
        LexResult lex = SmeLexer.lex(file, source);
        all.addAll(lex.diagnostics());
        ParseResult parsed = SmeParser.parse(file, lex.tokens());
        all.addAll(parsed.diagnostics());
        Map<String, String> snapshot = SmeSourceRegistry.snapshot();
        List<StoryValidationResult> results = List.of();
        try {
            for (StoryNode story : parsed.stories()) {
                SmeSourceRegistry.claimAll(file, story);
            }
            results = SmeValidator.validate(file, parsed.stories());
            for (StoryValidationResult result : results) {
                all.addAll(result.diagnostics());
            }
        } finally {
            SmeSourceRegistry.restore(snapshot);
        }
        List<SmeDiagnostic> errors = all.stream().filter(d -> d.severity() == Severity.ERROR).toList();
        List<SmeDiagnostic> warnings = all.stream().filter(d -> d.severity() != Severity.ERROR).toList();
        return new Report(errors, warnings, results, file);
    }

    static void clean(Report report, Set<String> allowedWarnings) {
        check(report.errors().isEmpty(), report.file() + " has no errors: " + format(report.errors()));
        List<SmeDiagnostic> unexpected = report.warnings().stream().filter(d -> !allowedWarnings.contains(d.code())).toList();
        check(unexpected.isEmpty(), report.file() + " has no unexpected warnings: " + format(unexpected));
    }

    static String format(List<SmeDiagnostic> diagnostics) {
        StringBuilder out = new StringBuilder();
        for (SmeDiagnostic d : diagnostics) {
            out.append("\n      ").append(d.format());
        }
        return out.toString();
    }

    static void compile(Report report) {
        for (StoryValidationResult result : report.results()) {
            if (result.hasErrors()) continue;
            try {
                SmeCompiler.compile(report.file(), result.story(), result.varTypes());
                check(true, "compiled");
            } catch (Throwable t) {
                check(false, report.file() + " compiles offline: " + t);
            }
        }
    }

    static final String VILLAGE = """
            story village {
                var village.reputation = 0
                var player.has_met_guard = false

                npc "storymodengine:guard" {
                    on interact {
                        if player.has("emerald", 5) and village.reputation >= 0 {
                            player.take("emerald", 5)
                            village.reputation += 1
                            self.say("Проходи, {player.name}. Репутация: {village.reputation}")
                            await self.move_to(waypoint("gate"))
                            start quest village_trial
                        } else {
                            start dialogue guard_poor
                        }
                    }
                    on shift_interact when player.sneaking {
                        self.look_at_player()
                    }
                    on hit {
                        self.attack(attacker)
                        village.reputation -= 1
                    }
                    on death {
                        village.reputation -= 10
                        player.message("Страж пал. Убийца: {attacker.name}")
                    }
                    on near 6 {
                        if not player.has_met_guard {
                            player.has_met_guard = true
                            self.say("Стой! Кто идёт?")
                        }
                    }
                }

                item storymodengine:ring {
                    cooldown 1s
                    on use {
                        let power = 2 + player.level / 10
                        player.heal(power)
                        item.damage(1)
                        repeat 3 {
                            player.play_sound("minecraft:entity.experience_orb.pickup")
                            wait 5
                        }
                    }
                    on hit {
                        target.ignite(3)
                        target.damage(4 + player.level)
                        if target.health <= 0 { player.give("emerald", 1) }
                    }
                }

                dialogue guard_poor {
                    Guard: "У тебя {player.count(\\"emerald\\")} изумрудов, а нужно 5."
                    choice {
                        "Я вернусь." { end }
                        "Пропусти так." when village.reputation >= 10 {
                            village.reputation -= 5
                            jump pass
                        }
                    }
                    node pass
                    gate village.reputation >= 0
                    Guard: "Ладно, {player.name}, проходи."
                    end
                }

                quest village_trial {
                    title "Испытание стража"
                    description "Докажи, что достоин."
                    objective kill zombie 3
                    reward { item emerald 3  xp 100 }
                }

                on player enters "village_gate" once {
                    start dialogue guard_poor
                }
                on quest.completed when quest_done("village_trial") {
                    village.reputation += 5
                    let bonus = random(1, 3)
                    give("emerald", bonus)
                }
                on time 18000 {
                    wait until world.is_day
                    player.message("Новый день: {world.day}")
                }

                sequence patrol_demo {
                    let guard = npc("guard")
                    if guard {
                        await guard.move_to(pos(10, 64, 10))
                        guard.say("Всё спокойно.")
                    }
                }
            }
            """;

    static void newSyntax() {
        Report report = analyze("village.sme", VILLAGE);
        clean(report, Set.of("SME302", "SME304"));
        compile(report);
    }

    static final String PROLOGUE = """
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
                    Guard: "Then welcome, traveller."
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
                        wait 3s
                        give player diamond 1
                        play_sound minecraft:block.note_block.bass
                        npc_move_to "guard" 10 64 -5
                        if raycast.entity {
                            give player emerald 1
                        }
                    }
                }

                npc "OldGuard" {
                    model "player_model"
                    pos 10 64 -5
                    behavior passive
                    onInteract {
                        play_sound "minecraft:entity.villager.ambient"
                    }
                }
            }
            """;

    static void legacy() throws Exception {
        Report report = analyze("prologue.sme", PROLOGUE);
        clean(report, Set.of("SME302", "SME304", "SME600", "SME601"));
        check(report.hasWarning("SME600"), "old onInteract form is flagged as a warning");
        check(report.hasWarning("SME601"), "npc data fields are flagged as a warning");
        compile(report);

        Path stories = ROOT.resolve("run/resourcepacks/SME Project/data");
        if (Files.isDirectory(stories)) {
            try (Stream<Path> files = Files.walk(stories)) {
                for (Path file : files.filter(p -> p.toString().endsWith(".sme")).toList()) {
                    clean(analyze(file.getFileName().toString(), Files.readString(file)), Set.of("SME302", "SME304", "SME600", "SME601"));
                }
            }
        }

        Path examples = ROOT.resolve("STORY_SCRIPTING_EXAMPLES.md");
        if (Files.isRegularFile(examples)) {
            Matcher matcher = Pattern.compile("```sme\\R(.*?)```", Pattern.DOTALL).matcher(Files.readString(examples));
            int index = 0;
            while (matcher.find()) {
                String block = matcher.group(1);
                index++;
                if (!block.contains("story ") || block.contains("...")) continue;
                Report doc = analyze("examples.md#" + index, block);
                check(doc.errors().stream().noneMatch(d -> d.code().startsWith("SME0") || d.code().startsWith("SME1")),
                        "doc example " + index + " parses: " + format(doc.errors()));
            }
        }
    }

    static void expectError(String code, String body) {
        Report report = analyze("bad.sme", "story bad {\n var bad.count = 0\n" + body + "\n}");
        check(report.hasError(code), "expected " + code + " for: " + body.strip() + " — got " + format(report.errors()));
    }

    static void negatives() {
        expectError("SME403", "npc \"g\" { on interact { self.fly_away() } }");
        expectError("SME403", "npc \"g\" { on interact { player.health() } }");
        expectError("SME403", "npc \"g\" { on interact { let a = player.heal } }");
        expectError("SME206", "on time 100 { self.say(\"hi\") }");
        expectError("SME206", "npc \"g\" { on interact { attacker.damage(1) } }");
        expectError("SME404", "npc \"g\" { on interact { await self.say(\"hi\") } }");
        expectError("SME400", "on time 100 { summon_dragon(1) }");
        expectError("SME401", "on time 100 { player.give(\"emerald\") }");
        expectError("SME401", "on time 100 { give(\"emerald\", 1, 2) }");
        expectError("SME203", "on time 100 { player.give(\"emerald\", amount) }");
        expectError("SME204", "on time 100 { total = 5 }");
        expectError("SME207", "on time 100 { let player = 1 }");
        expectError("SME305", "dialogue d { Guard: \"hi\"  { wait until bad.count > 1 }  end }");
        expectError("SME138", "sequence a { }  on time 100 { call a 5 }");
        expectError("SME134", "npc \"g\" { on explode { } }");
        expectError("SME128", "item storymodengine:x { on throw { } }");
        expectError("SME136", "npc \"g\" { on near 500 { } }");
        expectError("SME405", "on time 100 { player.name + 1 }".replace("player.name + 1", "max(1, 2) + 1"));
        expectError("SME400", "on time 100 { fly_to_moon player 1 }");
        expectError("SME205", "var bad.flag = false  on time 100 { bad.flag += 1 }");
        expectError("SME203", "dialogue d { Guard: \"Привет, {nobody}\"  end }");
    }

    static void texts() {
        SmeText.reset();
        SmeText.declare(Map.of("village.reputation", SmeValueType.INT));
        FlowContext fc = context();
        same("plain", SmeText.resolve(fc, "plain"), "text without braces is untouched");
        same("Итого 6", SmeText.resolve(fc, "Итого {2 * 3}"), "dialogue text interpolation");
        same("{} code", SmeText.resolve(fc, "{} code"), "dialogue text with empty braces");
        same("{x} code", SmeText.resolve(fc, SmeLexer.ESCAPED_OPEN + "x" + SmeLexer.ESCAPED_CLOSE + " code"), "escaped braces in dialogue text");
        same("<b>bold</b> 4", SmeText.resolve(fc, "<b>bold</b> {2 + 2}"), "markup survives interpolation");
    }

    static void edits() {
        String id = "storymodengine:guard";
        var handlers = com.dimalab.storymodengine.common.scripting.SmeEdit.npcHandlers(VILLAGE, id);
        same(5, handlers.size(), "handlers found in npc block");
        same("interact", handlers.get(0).event(), "first handler");
        same("near", handlers.get(4).event(), "last handler");
        check(com.dimalab.storymodengine.common.scripting.SmeEdit.handlerText(VILLAGE, handlers.get(3)).startsWith("on death {"), "handler text is dedented");

        String[] sources = {
                "story s {\n\n    npc \"storymodengine:guard\" {\n        on interact {\n            self.say(\"hi\")\n        }\n    }\n}\n",
                "story s {\n    npc \"guard\" { }\n}\n",
                "story s {\n    var s.x = 0\n}\n",
                "story s { }\n",
        };
        for (String source : sources) {
            for (String event : new String[]{"hit", "death", "near", "shift_interact"}) {
                var insertion = com.dimalab.storymodengine.common.scripting.SmeEdit.addNpcHandler(source, id, event);
                check(insertion != null, "insertion exists for " + event);
                if (insertion == null) continue;
                String edited = com.dimalab.storymodengine.common.scripting.SmeEdit.apply(source, insertion);
                Report report = analyze("edit.sme", edited);
                check(report.errors().isEmpty(), "edited source is valid for " + event + ": " + format(report.errors()) + "\n" + edited);
                var after = com.dimalab.storymodengine.common.scripting.SmeEdit.npcHandlers(edited, id);
                check(after.stream().anyMatch(h -> h.event().equals(event)), "handler " + event + " present after insertion:\n" + edited);
                String[] lines = edited.split("\n", -1);
                check(insertion.caretLine() < lines.length && lines[insertion.caretLine()].isBlank(), "caret lands on the empty body line for " + event + ":\n" + edited);
            }
        }
        check(com.dimalab.storymodengine.common.scripting.SmeEdit.addNpcHandler("// empty", id, "hit") == null, "no story — no insertion");
    }

    static void api() {
        SmeApi.Member move = SmeApi.find(SmeApi.NPC, "move_to");
        check(move != null && move.awaitable(), "npc.move_to is bridged from npc_move_to and awaitable");
        check(SmeApi.find(SmeApi.NPC, "health") != null, "npc inherits entity members");
        check(SmeApi.find(SmeApi.PLAYER, "damage") != null, "player inherits entity members");
        check(SmeApi.find(SmeApi.ENTITY, "say") == null, "plain entity has no npc-only members");
        check(SmeApi.global("give") != null, "flat command is callable as a function");
        check(SmeApi.members(SmeApi.NPC).size() > 40, "npc member list for the editor: " + SmeApi.members(SmeApi.NPC).size());
        System.out.println("API: player=" + SmeApi.members(SmeApi.PLAYER).size() + " npc=" + SmeApi.members(SmeApi.NPC).size()
                + " entity=" + SmeApi.members(SmeApi.ENTITY).size() + " item=" + SmeApi.members(SmeApi.ITEM).size()
                + " globals=" + SmeApi.globals().size());
    }
}

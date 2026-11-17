package com.dimalab.storymodengine.common.scripting;

import com.dimalab.storymodengine.common.entity.npc.NpcTemplateSync;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.scripting.ast.StoryNode;
import com.dimalab.storymodengine.common.scripting.compiler.SmeCompiler;
import com.dimalab.storymodengine.common.scripting.diagnostics.DiagnosticReporter;
import com.dimalab.storymodengine.common.scripting.lexer.LexResult;
import com.dimalab.storymodengine.common.scripting.lexer.SmeLexer;
import com.dimalab.storymodengine.common.scripting.parser.ParseResult;
import com.dimalab.storymodengine.common.scripting.parser.SmeParser;
import com.dimalab.storymodengine.common.scripting.registry.SmeSourceRegistry;
import com.dimalab.storymodengine.common.scripting.validation.SmeValidator;
import com.dimalab.storymodengine.common.scripting.validation.StoryValidationResult;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class SmeScripts {

    public static final String DIRECTORY = "storymodengine/stories";
    public static final String EXTENSION = ".sme";

    private SmeScripts() {
    }

    public static boolean isScriptPath(String path) {
        return path.startsWith(DIRECTORY + "/") && path.endsWith(EXTENSION);
    }

    public static Map<ResourceLocation, String> read(ResourceManager resourceManager) {
        Map<ResourceLocation, String> sources = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Resource> entry
                : resourceManager.listResources(DIRECTORY, loc -> loc.getPath().endsWith(EXTENSION)).entrySet()) {
            try (InputStream in = entry.getValue().open()) {
                sources.put(entry.getKey(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                EngineLog.channel("SME").error("Failed to read " + entry.getKey(), e);
            }
        }
        return sources;
    }

    public static LoadSummary loadAll(Map<ResourceLocation, String> sources) {
        SmeSourceRegistry.reset();
        com.dimalab.storymodengine.common.scripting.validation.PendingZoneChecks.clear();
        com.dimalab.storymodengine.common.item.ItemEvents.reset();
        com.dimalab.storymodengine.common.entity.npc.template.NpcLogicRegistry.reset();
        com.dimalab.storymodengine.common.scripting.api.SmeText.reset();

        List<ParsedFile> parsedFiles = new ArrayList<>();
        int errorCount = 0;
        for (Map.Entry<ResourceLocation, String> entry : sources.entrySet()) {
            String file = entry.getKey().toString();
            LexResult lex = SmeLexer.lex(file, entry.getValue());
            errorCount += DiagnosticReporter.report(file, lex.diagnostics());
            ParseResult parsed = SmeParser.parse(file, lex.tokens());
            errorCount += DiagnosticReporter.report(file, parsed.diagnostics());
            parsedFiles.add(new ParsedFile(file, parsed.stories()));
        }

        for (ParsedFile pf : parsedFiles) {
            for (StoryNode story : pf.stories()) {
                SmeSourceRegistry.claimAll(pf.file(), story);
            }
        }

        int storiesCompiled = 0;
        for (ParsedFile pf : parsedFiles) {
            for (StoryValidationResult result : SmeValidator.validate(pf.file(), pf.stories())) {
                errorCount += DiagnosticReporter.report(pf.file(), result.diagnostics());
                if (!result.hasErrors()) {
                    SmeCompiler.compile(pf.file(), result.story(), result.varTypes());
                    storiesCompiled++;
                }
            }
        }

        EngineLog.channel("SME").info("[reload] {} file(s) processed, {} stor{} compiled, {} error(s)",
                parsedFiles.size(), storiesCompiled, storiesCompiled == 1 ? "y" : "ies", errorCount);

        NpcTemplateSync.broadcast();
        return new LoadSummary(parsedFiles.size(), storiesCompiled, errorCount);
    }

    public record LoadSummary(int files, int stories, int errors) {
    }

    private record ParsedFile(String file, List<StoryNode> stories) {
    }
}

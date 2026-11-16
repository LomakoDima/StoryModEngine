package com.dimalab.storymodengine.compat.oculus;

import com.dimalab.storymodengine.client.model.gpu.InstancedShader;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.compat.oculus.mixin.ProgramSourceAccessor;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.blending.AlphaTests;
import net.irisshaders.iris.gl.state.FogMode;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.shaderpack.loading.ProgramId;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

public final class OculusInstancingIntegration {

    private static final String MERGED_SHADER_NAME = "storymodengine_instanced";

    private static WorldRenderingPipeline lastSeenPipeline;

    private OculusInstancingIntegration() {
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) {
            return;
        }
        WorldRenderingPipeline current = Iris.getPipelineManager().getPipelineNullable();
        if (current == lastSeenPipeline) {
            return;
        }
        lastSeenPipeline = current;
        if (current instanceof IrisRenderingPipeline irisPipeline) {
            rebuild(irisPipeline);
        } else {
            InstancedShader.clearActiveOverride();
        }
    }

    private static void rebuild(IrisRenderingPipeline pipeline) {
        try {
            IrisRenderingPipelineExtension extension = (IrisRenderingPipelineExtension) pipeline;
            ProgramSource donor = resolveDonor(extension.sme$getProgramSet());
            if (donor == null) {
                EngineLog.channel("Oculus").info("Shader pack has no entities/basic/textured gbuffers program; instanced models use the immediate fallback");
                InstancedShader.clearActiveOverride();
                return;
            }
            String donorVertexSource = donor.getVertexSource().orElse(null);
            if (donorVertexSource == null) {
                EngineLog.channel("Oculus").info("Shader pack program {} has no vertex source; instanced models use the immediate fallback", donor.getName());
                InstancedShader.clearActiveOverride();
                return;
            }
            String mergedVertexSource = InstancedVertexMerger.merge(donorVertexSource);
            dumpForDebugging(donor.getName(), mergedVertexSource);
            ProgramSource mergedSource = ProgramSourceAccessor.sme$create(
                    MERGED_SHADER_NAME,
                    mergedVertexSource,
                    donor.getGeometrySource().orElse(null),
                    donor.getTessControlSource().orElse(null),
                    donor.getTessEvalSource().orElse(null),
                    donor.getFragmentSource().orElse(null),
                    donor.getDirectives(),
                    donor.getParent());
            ShaderInstance merged = extension.sme$createShader(
                    MERGED_SHADER_NAME,
                    mergedSource,
                    ProgramId.Entities,
                    AlphaTests.ONE_TENTH_ALPHA,
                    DefaultVertexFormat.NEW_ENTITY,
                    FogMode.PER_VERTEX,
                    false,
                    false,
                    false,
                    false);
            InstancedShader.setActiveOverride(merged);
            EngineLog.channel("Oculus").info("Instanced models are lit by the shader pack program {}", donor.getName());
        } catch (Throwable e) {
            EngineLog.channel("Oculus").error("Could not build a shader-pack-aware instanced shader; instanced models use the immediate fallback", e);
            InstancedShader.clearActiveOverride();
        }
    }

    private static void dumpForDebugging(String donorName, String mergedVertexSource) {
        if (FMLEnvironment.production) {
            return;
        }
        try {
            Path dir = FMLPaths.GAMEDIR.get().resolve("sme_cache").resolve("oculus-debug");
            Files.createDirectories(dir);
            Files.writeString(dir.resolve(donorName + ".vsh"), mergedVertexSource);
        } catch (Exception e) {
            EngineLog.channel("Oculus").warn("Could not write the debug shader dump for {}: {}", donorName, e.toString());
        }
    }

    private static ProgramSource resolveDonor(ProgramSet programSet) {
        if (programSet == null) {
            return null;
        }
        Optional<ProgramSource> donor = programSet.getGbuffersEntities()
                .or(programSet::getGbuffersBasic)
                .or(programSet::getGbuffersTextured)
                .or(programSet::getGbuffersTexturedLit);
        return donor.orElse(null);
    }
}

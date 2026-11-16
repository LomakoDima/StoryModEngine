package com.dimalab.storymodengine.compat.oculus.mixin;

import com.dimalab.storymodengine.compat.oculus.IrisRenderingPipelineExtension;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.gl.state.FogMode;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.shaderpack.loading.ProgramId;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.IOException;

@Mixin(value = IrisRenderingPipeline.class, remap = false)
public abstract class IrisRenderingPipelineMixin implements IrisRenderingPipelineExtension {

    @Unique
    private ProgramSet sme$programSet;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void sme$captureProgramSet(ProgramSet programSet, CallbackInfo ci) {
        this.sme$programSet = programSet;
    }

    @Override
    @Unique
    public ProgramSet sme$getProgramSet() {
        return this.sme$programSet;
    }

    @Override
    @Invoker("createShader")
    public abstract ShaderInstance sme$createShader(String name, ProgramSource source, ProgramId programId,
                                                      AlphaTest fallbackAlpha, VertexFormat vertexFormat,
                                                      FogMode fogMode, boolean isIntensity, boolean isFullbright,
                                                      boolean isGlint, boolean isText) throws IOException;
}

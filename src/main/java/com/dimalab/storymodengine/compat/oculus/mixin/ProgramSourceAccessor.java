package com.dimalab.storymodengine.compat.oculus.mixin;

import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.properties.ProgramDirectives;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = ProgramSource.class, remap = false)
public interface ProgramSourceAccessor {

    @Invoker("<init>")
    static ProgramSource sme$create(String name, String vertexSource, String geometrySource, String tessControlSource,
                                     String tessEvalSource, String fragmentSource, ProgramDirectives directives,
                                     ProgramSet parent) {
        throw new AssertionError("Mixin did not apply");
    }
}

package com.dimalab.storymodengine.compat.oculus;

import com.dimalab.storymodengine.client.model.gpu.InstancedShader;
import io.github.douira.glsl_transformer.ast.node.TranslationUnit;
import io.github.douira.glsl_transformer.ast.query.Root;
import io.github.douira.glsl_transformer.ast.transform.ASTInjectionPoint;
import io.github.douira.glsl_transformer.ast.transform.JobParameters;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;

import java.util.function.BiConsumer;

public final class InstancedVertexMerger {

    private InstancedVertexMerger() {
    }

    public static String merge(String donorVertexSource) {
        donorVertexSource = donorVertexSource.replace("ftransform()", "(gl_ProjectionMatrix * gl_ModelViewMatrix * gl_Vertex)");

        SingleASTTransformer<JobParameters> transformer = new SingleASTTransformer<>();
        BiConsumer<TranslationUnit, Root> rewrite = (tree, root) -> {
            root.replaceReferenceExpressions(transformer, "gl_Vertex",
                    "vec4((" + InstancedShader.Layout.ATTR_INSTANCE_MODEL_VIEW + " * vec4(Position, 1.0)).xyz, 1.0)");
            root.replaceReferenceExpressions(transformer, "gl_Normal",
                    "(" + InstancedShader.Layout.ATTR_INSTANCE_NORMAL_MATRIX + " * Normal)");
            root.replaceReferenceExpressions(transformer, "gl_MultiTexCoord1",
                    "vec4(vec2(" + InstancedShader.Layout.ATTR_INSTANCE_LIGHT + "), 0.0, 1.0)");

            tree.parseAndInjectNodes(transformer, ASTInjectionPoint.BEFORE_DECLARATIONS,
                    "#extension GL_EXT_gpu_shader4 : enable\n",
                    "attribute mat4 " + InstancedShader.Layout.ATTR_INSTANCE_MODEL_VIEW + ";",
                    "attribute mat3 " + InstancedShader.Layout.ATTR_INSTANCE_NORMAL_MATRIX + ";",
                    "attribute ivec2 " + InstancedShader.Layout.ATTR_INSTANCE_OVERLAY + ";",
                    "attribute ivec2 " + InstancedShader.Layout.ATTR_INSTANCE_LIGHT + ";",
                    "attribute vec3 Position;",
                    "attribute vec3 Normal;");
        };
        transformer.setTransformation(rewrite);
        return transformer.transform(donorVertexSource);
    }
}

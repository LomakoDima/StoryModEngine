import com.dimalab.storymodengine.api.model.LayerBlendMode;
import com.dimalab.storymodengine.client.model.AnimationPose;
import com.dimalab.storymodengine.client.model.ModelInstance;
import com.dimalab.storymodengine.client.model.RuntimeNode;
import com.dimalab.storymodengine.common.model.AnimationClip;
import com.dimalab.storymodengine.common.model.ModelDefinition;
import com.dimalab.storymodengine.common.model.ModelMetadata;
import com.dimalab.storymodengine.common.model.Primitive;
import com.dimalab.storymodengine.common.model.anim.AnimationLibrary;
import com.dimalab.storymodengine.common.model.gltf.GltfModelParser;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

import java.nio.file.Files;
import java.nio.file.Path;

public class GroundCheck {

    static final Path RES = Path.of(System.getProperty("sme.root", "../..")).resolve("src/main/resources/assets/storymodengine/storymodengine");

    public static void main(String[] args) throws Exception {
        ResourceLocation id = new ResourceLocation("storymodengine", "storymodengine/models/player_model_slim.gltf");
        ModelDefinition def = GltfModelParser.parse(id, Files.readAllBytes(RES.resolve("models/player_model_slim.gltf")), null, ModelMetadata.EMPTY);
        AnimationLibrary library = AnimationLibrary.parse(new ResourceLocation("storymodengine", "player_vanilla"),
                JsonParser.parseString(Files.readString(RES.resolve("animations/player_vanilla.smeanim"))).getAsJsonObject());
        ModelInstance instance = new ModelInstance(def);
        int failures = 0;
        for (String name : args) {
            AnimationClip clip = AnimationLibrary.bake(library.clips().get(name), def);
            StringBuilder line = new StringBuilder(String.format("%-16s", name));
            for (int i = 0; i <= 48; i++) {
                float phase = i / 48f;
                for (RuntimeNode root : instance.roots()) root.resetPoseRecursive();
                AnimationPose.sample(clip, phase * clip.duration(), null).applyTo(instance.nodesByIndex(), LayerBlendMode.OVERRIDE, 1f);
                for (RuntimeNode root : instance.roots()) root.updateHierarchy();
                float min = Float.MAX_VALUE;
                for (RuntimeNode node : instance.nodesByIndex().values()) {
                    if (node.definition().mesh() == null) continue;
                    for (Primitive primitive : node.definition().mesh().primitives()) {
                        float[] p = primitive.vertices().positions();
                        for (int v = 0; v + 2 < p.length; v += 3) {
                            Vector3f w = node.globalMatrix().transformPosition(new Vector3f(p[v], p[v + 1], p[v + 2]));
                            min = Math.min(min, w.y);
                        }
                    }
                }
                if (i % 4 == 0) line.append(String.format(" %+.2f", min));
                if (min < -0.12f || min > 0.15f) failures++;
            }
            System.out.println(line);
        }
        System.out.println(failures == 0 ? "GROUND OK" : failures + " samples off the ground");
    }
}

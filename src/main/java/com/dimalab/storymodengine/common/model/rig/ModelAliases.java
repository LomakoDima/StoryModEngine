package com.dimalab.storymodengine.common.model.rig;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.model.ModelDefinition;
import com.dimalab.storymodengine.common.model.ModelNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class ModelAliases {

    private ModelAliases() {
    }

    public static ModelDefinition apply(ModelDefinition source, Map<String, String> aliases) {
        if (aliases.isEmpty()) {
            return source;
        }
        List<ModelNode> roots = new ArrayList<>(source.roots());
        for (Map.Entry<String, String> entry : aliases.entrySet()) {
            String engineName = entry.getKey();
            String actualName = entry.getValue();
            ModelNode target = source.nodeByName(actualName);
            if (target == null) {
                EngineLog.channel("Model").warn("{}: alias '{}' names missing node '{}'",
                        source.id(), engineName, actualName);
                continue;
            }

            ModelNode renamed = new ModelNode(target.index(), engineName, target.bindTranslation(),
                    target.bindRotation(), target.bindScale(), target.mesh(), target.skin());
            for (ModelNode child : target.children()) {
                renamed.addChild(child);
            }

            ModelNode parent = target.parent();
            if (parent == null) {
                int index = roots.indexOf(target);
                if (index >= 0) {
                    roots.set(index, renamed);
                }
            } else {
                parent.replaceChild(target, renamed);
            }
        }
        return new ModelDefinition(source.id(), roots, source.animations(), source.metadata());
    }
}

package com.dimalab.storymodengine.common.scripting.api;

import com.dimalab.storymodengine.api.scripting.annotation.SmeMember;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.ModFileScanData;

import java.lang.annotation.ElementType;
import java.util.LinkedHashSet;
import java.util.Set;

public final class SmeApiDiscovery {

    private static final org.objectweb.asm.Type SME_MEMBER = org.objectweb.asm.Type.getType(SmeMember.class);

    private SmeApiDiscovery() {
    }

    public static void run(String modId) {
        ModFileScanData scanData = ModList.get().getModFileById(modId).getFile().getScanResult();
        Set<String> owners = new LinkedHashSet<>();
        for (ModFileScanData.AnnotationData data : scanData.getAnnotations()) {
            if (data.targetType() == ElementType.METHOD && SME_MEMBER.equals(data.annotationType())) {
                owners.add(data.clazz().getClassName());
            }
        }
        int discovered = 0;
        for (String className : owners) {
            if (className.equals(SmeBuiltins.class.getName())) continue;
            try {
                discovered += SmeApi.registerAll(Class.forName(className, true, SmeApiDiscovery.class.getClassLoader()));
            } catch (ClassNotFoundException e) {
                EngineLog.channel("SME").warn("[{}] Failed to load @SmeMember owner {}: {}", modId, className, e.toString());
            }
        }
        if (discovered > 0) {
            EngineLog.channel("SME").info("[{}] @SmeMember discovered {} member(s)", modId, discovered);
        }
    }
}

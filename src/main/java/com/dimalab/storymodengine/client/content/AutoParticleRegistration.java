package com.dimalab.storymodengine.client.content;

import com.dimalab.storymodengine.common.content.ContentDescriptor;
import com.dimalab.storymodengine.common.content.ContentDiscovery;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AutoParticleRegistration {

    private static final Logger LOGGER = LoggerFactory.getLogger(AutoParticleRegistration.class);

    private AutoParticleRegistration() {
    }

    public static void register(IEventBus modEventBus, String modId) {
        modEventBus.addListener((RegisterParticleProvidersEvent event) -> onRegister(event, modId));
    }

    private static void onRegister(RegisterParticleProvidersEvent event, String modId) {
        int registered = 0;
        for (ContentDescriptor<?> descriptor : ContentDiscovery.getDiscovered()) {
            if (descriptor.id().getNamespace().equals(modId)
                    && SimpleParticleType.class.isAssignableFrom(descriptor.contentType())) {
                @SuppressWarnings("unchecked")
                ContentDescriptor<SimpleParticleType> particle = (ContentDescriptor<SimpleParticleType>) descriptor;
                event.registerSprite(particle.supplier().get(), new AutoParticle.Provider());
                registered++;
            }
        }
        LOGGER.info("[{}] Registered the default renderer for {} @AutoContent particle(s)", modId, registered);
    }
}

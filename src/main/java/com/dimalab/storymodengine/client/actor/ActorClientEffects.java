package com.dimalab.storymodengine.client.actor;

import com.dimalab.storymodengine.client.vfx.ActorVfx;
import com.dimalab.storymodengine.common.actor.ActorKind;
import com.dimalab.storymodengine.common.actor.SmeActorEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.Map;

public final class ActorClientEffects {

    private static final int MAX_PARTICLES_PER_TICK = 40;

    private static final Map<Integer, LoopSound> LOOPS = new HashMap<>();
    private static final Map<Integer, double[]> ACCUMULATORS = new HashMap<>();

    private ActorClientEffects() {
    }

    public static void tick(SmeActorEntity actor) {
        ActorKind kind = actor.kind();
        if (kind == ActorKind.PARTICLE) {
            particles(actor);
        } else if (kind == ActorKind.SOUND) {
            sound(actor);
        } else if (kind == ActorKind.VFX) {
            ActorVfx.tick(actor);
        } else if (kind == ActorKind.VIDEO) {
            com.dimalab.storymodengine.client.video.ActorVideo.tick(actor);
        }
    }

    private static double distanceToPlayer(SmeActorEntity actor) {
        Player player = Minecraft.getInstance().player;
        return player == null ? Double.MAX_VALUE : Math.sqrt(actor.distanceToSqr(player));
    }

    private static void particles(SmeActorEntity actor) {
        if (distanceToPlayer(actor) > actor.propDouble("range")) {
            return;
        }
        ResourceLocation id = ResourceLocation.tryParse(actor.propString("particle"));
        ParticleType<?> type = id == null ? null : ForgeRegistries.PARTICLE_TYPES.getValue(id);
        if (!(type instanceof SimpleParticleType simple)) {
            return;
        }
        double[] state = ACCUMULATORS.computeIfAbsent(actor.getId(), key -> new double[2]);
        state[0] += actor.propDouble("rate") / 20.0;
        int count = Math.min(MAX_PARTICLES_PER_TICK, (int) state[0]);
        state[0] -= count;
        RandomSource random = actor.level().getRandom();
        double spread = actor.propDouble("spread");
        double speed = actor.propDouble("speed");
        for (int i = 0; i < count; i++) {
            double x = actor.getX() + (random.nextDouble() * 2.0 - 1.0) * spread;
            double y = actor.getY() + 0.25 + (random.nextDouble() * 2.0 - 1.0) * spread;
            double z = actor.getZ() + (random.nextDouble() * 2.0 - 1.0) * spread;
            actor.level().addParticle(simple, x, y, z,
                    (random.nextDouble() * 2.0 - 1.0) * speed, random.nextDouble() * speed, (random.nextDouble() * 2.0 - 1.0) * speed);
        }
    }

    private static SoundEvent eventOf(SmeActorEntity actor) {
        ResourceLocation id = ResourceLocation.tryParse(actor.propString("sound"));
        return id == null ? null : SoundEvent.createVariableRangeEvent(id);
    }

    private static void sound(SmeActorEntity actor) {
        double range = actor.propDouble("range");
        boolean near = distanceToPlayer(actor) <= range;
        String signature = actor.propString("sound") + "|" + actor.propDouble("volume") + "|" + actor.propDouble("pitch") + "|" + actor.propString("mode");
        LoopSound loop = LOOPS.get(actor.getId());
        if (loop != null && (loop.isStopped() || !signature.equals(loop.signature))) {
            loop.finish();
            LOOPS.remove(actor.getId());
            loop = null;
        }
        if (!near) {
            return;
        }
        SoundEvent event = eventOf(actor);
        if (event == null) {
            return;
        }
        if ("interval".equals(actor.propString("mode"))) {
            double[] state = ACCUMULATORS.computeIfAbsent(actor.getId(), key -> new double[2]);
            state[1] -= 1.0;
            if (state[1] <= 0.0) {
                state[1] = actor.propDouble("interval") * 20.0;
                Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(event, SoundSource.AMBIENT,
                        (float) actor.propDouble("volume"), (float) actor.propDouble("pitch"), actor.level().getRandom(),
                        actor.getX(), actor.getY(), actor.getZ()));
            }
            return;
        }
        if (loop == null) {
            loop = new LoopSound(actor, event, signature);
            LOOPS.put(actor.getId(), loop);
            Minecraft.getInstance().getSoundManager().play(loop);
        }
    }

    private static final class LoopSound extends AbstractTickableSoundInstance {

        private final SmeActorEntity actor;
        private final String signature;

        private LoopSound(SmeActorEntity actor, SoundEvent event, String signature) {
            super(event, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.actor = actor;
            this.signature = signature;
            this.looping = true;
            this.delay = 0;
            this.volume = (float) actor.propDouble("volume");
            this.pitch = (float) actor.propDouble("pitch");
            this.attenuation = SoundInstance.Attenuation.LINEAR;
            this.x = actor.getX();
            this.y = actor.getY();
            this.z = actor.getZ();
        }

        @Override
        public void tick() {
            if (actor.isRemoved() || distanceToPlayer(actor) > actor.propDouble("range") * 1.25) {
                finish();
                return;
            }
            this.x = actor.getX();
            this.y = actor.getY();
            this.z = actor.getZ();
        }

        private void finish() {
            stop();
        }
    }
}

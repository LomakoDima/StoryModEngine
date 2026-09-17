package com.dimalab.storymodengine.client.content;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class AutoParticle extends TextureSheetParticle {

    private AutoParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
        super(level, x, y, z, dx, dy, dz);
        this.gravity = 1.0F;
        this.lifetime = 20 + this.random.nextInt(20);
    }

    @Override
    public void tick() {
        super.tick();
        this.setAlpha(1.0F - (float) this.age / (float) this.lifetime);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static final class Provider implements ParticleProvider.Sprite<SimpleParticleType> {
        @Override
        public TextureSheetParticle createParticle(SimpleParticleType type, ClientLevel level,
                                                     double x, double y, double z,
                                                     double dx, double dy, double dz) {
            return new AutoParticle(level, x, y, z, dx, dy, dz);
        }
    }
}

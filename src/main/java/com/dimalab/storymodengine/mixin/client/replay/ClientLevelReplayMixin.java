package com.dimalab.storymodengine.mixin.client.replay;

import com.dimalab.storymodengine.client.replay.ReplayHooks;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class ClientLevelReplayMixin {

    @Inject(method = "playSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZJ)V", at = @At("HEAD"))
    private void sme$recordSound(double x, double y, double z, SoundEvent sound, SoundSource source, float volume, float pitch,
                                 boolean delayed, long seed, CallbackInfo ci) {
        ReplayHooks.sound(x, y, z, sound, source, volume, pitch, seed);
    }

    @Inject(method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V", at = @At("HEAD"))
    private void sme$recordEntitySound(Player player, Entity entity, Holder<SoundEvent> sound, SoundSource source, float volume,
                                       float pitch, long seed, CallbackInfo ci) {
        ReplayHooks.entitySound(player, entity, sound, source, volume, pitch, seed);
    }

    @Inject(method = "addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V", at = @At("HEAD"))
    private void sme$recordParticle(ParticleOptions options, double x, double y, double z, double dx, double dy, double dz, CallbackInfo ci) {
        ReplayHooks.particle(options, false, x, y, z, dx, dy, dz);
    }

    @Inject(method = "addParticle(Lnet/minecraft/core/particles/ParticleOptions;ZDDDDDD)V", at = @At("HEAD"))
    private void sme$recordForcedParticle(ParticleOptions options, boolean force, double x, double y, double z, double dx, double dy, double dz, CallbackInfo ci) {
        ReplayHooks.particle(options, force, x, y, z, dx, dy, dz);
    }

    @Inject(method = "addAlwaysVisibleParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V", at = @At("HEAD"))
    private void sme$recordVisibleParticle(ParticleOptions options, double x, double y, double z, double dx, double dy, double dz, CallbackInfo ci) {
        ReplayHooks.particle(options, true, x, y, z, dx, dy, dz);
    }

    @Inject(method = "levelEvent", at = @At("HEAD"))
    private void sme$levelEventStart(Player player, int type, BlockPos pos, int data, CallbackInfo ci) {
        ReplayHooks.levelEventStart(type, pos, data);
    }

    @Inject(method = "levelEvent", at = @At("RETURN"))
    private void sme$levelEventEnd(Player player, int type, BlockPos pos, int data, CallbackInfo ci) {
        ReplayHooks.levelEventEnd();
    }

    @Inject(method = "tickNonPassenger", at = @At("HEAD"))
    private void sme$entityTickStart(Entity entity, CallbackInfo ci) {
        ReplayHooks.entityTickStart();
    }

    @Inject(method = "tickNonPassenger", at = @At("RETURN"))
    private void sme$entityTickEnd(Entity entity, CallbackInfo ci) {
        ReplayHooks.entityTickEnd();
    }

    @Inject(method = "destroyBlockProgress", at = @At("HEAD"))
    private void sme$recordBreak(int breaker, BlockPos pos, int progress, CallbackInfo ci) {
        ReplayHooks.breakProgress(breaker, pos, progress);
    }
}

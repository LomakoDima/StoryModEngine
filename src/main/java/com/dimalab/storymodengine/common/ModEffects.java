package com.dimalab.storymodengine.common;

import com.dimalab.storymodengine.api.content.AutoContent;
import com.dimalab.storymodengine.common.content.ContentHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

import java.util.function.Supplier;

public class ModEffects {

    @AutoContent
    public static final Supplier<MobEffect> BLEEDING = ContentHolder.of(() -> new MobEffect(MobEffectCategory.HARMFUL, 0xA10000) {
        @Override
        public boolean isDurationEffectTick(int duration, int amplifier) {
            int interval = 25 >> amplifier;
            if (interval > 0) {
                return duration % interval == 0;
            }
            return true;
        }

        @Override
        public void applyEffectTick(LivingEntity entity, int amplifier) {
            if (entity.getHealth() > 1.0F) {
                entity.hurt(entity.damageSources().generic(), 1.0F);
            }
        }
    });
}

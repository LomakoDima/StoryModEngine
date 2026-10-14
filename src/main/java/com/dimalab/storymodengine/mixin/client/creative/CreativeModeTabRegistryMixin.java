package com.dimalab.storymodengine.mixin.client.creative;

import com.dimalab.storymodengine.client.creative.CreativeTabs;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.common.CreativeModeTabRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(value = CreativeModeTabRegistry.class, remap = false)
public abstract class CreativeModeTabRegistryMixin {

    @Inject(method = "getSortedCreativeModeTabs", at = @At("RETURN"), cancellable = true)
    private static void storymodengine$applyLayout(CallbackInfoReturnable<List<CreativeModeTab>> cir) {
        cir.setReturnValue(CreativeTabs.ordered(cir.getReturnValue()));
    }
}

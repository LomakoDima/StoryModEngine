package com.dimalab.storymodengine.mixin.client.runtime;

import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

@Mixin(TextureAtlas.class)
public abstract class TextureAtlasReloadMixin {

    @Shadow
    private Map<ResourceLocation, TextureAtlasSprite> texturesByName;

    @Unique
    private volatile Map<ResourceLocation, TextureAtlasSprite> storymodengine$previous = Map.of();

    @Inject(method = "upload", at = @At("HEAD"))
    private void storymodengine$keepPrevious(SpriteLoader.Preparations preparations, CallbackInfo ci) {
        Map<ResourceLocation, TextureAtlasSprite> current = this.texturesByName;
        if (current != null && !current.isEmpty()) this.storymodengine$previous = current;
    }

    @Inject(method = "getSprite", at = @At("RETURN"), cancellable = true)
    private void storymodengine$neverNull(ResourceLocation location, CallbackInfoReturnable<TextureAtlasSprite> cir) {
        if (cir.getReturnValue() != null) return;
        TextureAtlasSprite sprite = storymodengine$lookup(this.texturesByName, location);
        if (sprite == null) sprite = storymodengine$lookup(this.storymodengine$previous, location);
        if (sprite != null) cir.setReturnValue(sprite);
    }

    @Unique
    private static TextureAtlasSprite storymodengine$lookup(Map<ResourceLocation, TextureAtlasSprite> map, ResourceLocation location) {
        if (map == null || map.isEmpty()) return null;
        TextureAtlasSprite sprite = map.get(location);
        return sprite != null ? sprite : map.get(MissingTextureAtlasSprite.getLocation());
    }
}

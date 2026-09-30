package com.dimalab.storymodengine.client.vfx.render

import com.mojang.blaze3d.vertex.BufferBuilder
import net.minecraft.client.renderer.texture.OverlayTexture

object VfxVertexWriter {

    fun vertex(
        builder: BufferBuilder,
        entity: Boolean,
        x: Float, y: Float, z: Float,
        u: Float, v: Float,
        r: Int, g: Int, b: Int, a: Int,
        light: Int,
        nx: Float, ny: Float, nz: Float,
    ) {
        if (entity) {
            builder.vertex(x.toDouble(), y.toDouble(), z.toDouble())
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(nx, ny, nz)
                .endVertex()
        } else {
            builder.vertex(x.toDouble(), y.toDouble(), z.toDouble())
                .uv(u, v)
                .color(r, g, b, a)
                .uv2(light)
                .endVertex()
        }
    }

    fun quad(
        builder: BufferBuilder,
        entity: Boolean,
        x: Float, y: Float, z: Float,
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        u0: Float, v0: Float, u1: Float, v1: Float,
        r: Int, g: Int, b: Int, a: Int,
        light: Int,
        nx: Float, ny: Float, nz: Float,
    ) {
        vertex(builder, entity, x - ax - bx, y - ay - by, z - az - bz, u0, v1, r, g, b, a, light, nx, ny, nz)
        vertex(builder, entity, x - ax + bx, y - ay + by, z - az + bz, u0, v0, r, g, b, a, light, nx, ny, nz)
        vertex(builder, entity, x + ax + bx, y + ay + by, z + az + bz, u1, v0, r, g, b, a, light, nx, ny, nz)
        vertex(builder, entity, x + ax - bx, y + ay - by, z + az - bz, u1, v1, r, g, b, a, light, nx, ny, nz)
    }
}

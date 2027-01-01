package com.oliver.oikos.client;

import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** Retain the authored UVs, lighting and normals when redressing a shared cloth mesh. */
final class SilkSprites {
    private SilkSprites() {}

    static void remap(QuadView q, QuadEmitter out, TextureAtlasSprite original, TextureAtlasSprite sprite) {
        if (sprite == original) return;
        float du = (sprite.getU1() - sprite.getU0()) / (original.getU1() - original.getU0());
        float dv = (sprite.getV1() - sprite.getV0()) / (original.getV1() - original.getV0());
        for (int i = 0; i < 4; i++) out.uv(i,
                sprite.getU0() + du * (q.u(i) - original.getU0()),
                sprite.getV0() + dv * (q.v(i) - original.getV0()));
    }
}

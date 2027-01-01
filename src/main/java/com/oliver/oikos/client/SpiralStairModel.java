package com.oliver.oikos.client;

import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;

import java.util.List;
import java.util.function.Supplier;

/** All finishes share four flights and four independent top landings per reload. */
final class SpiralStairModel extends FurnitureModel {
    static final class Library extends FurnitureMeshes {
        Library(Renderer renderer) {
            super(renderer, "/assets/oikos/spiral/meshes.bin.gz", null);
        }

        BakedModel wrap(BakedModel model, String variant, TextureAtlasSprite[] boards) {
            if (variant.equals("inventory")) return model;
            int start = variant.indexOf("facing=");
            if (start < 0) return model;
            int end = variant.indexOf(',', start);
            var facing = Direction.byName(variant.substring(start + 7, end < 0 ? variant.length() : end));
            if (facing == null) return model;
            return new SpiralStairModel(model, this, boards, facing.get2DDataValue(), variant.contains("cap=true"));
        }
    }

    private final Library library;
    private final TextureAtlasSprite[] boards;
    private final Mesh[] parts;

    private SpiralStairModel(BakedModel model, Library library, TextureAtlasSprite[] boards, int rotation, boolean cap) {
        wrapped = model;
        this.library = library;
        this.boards = boards;
        Mesh flight = library.group("flight")[rotation];
        parts = cap ? new Mesh[]{flight, library.group("landing")[rotation]} : new Mesh[]{flight};
    }

    @Override public boolean isVanillaAdapter() { return false; }

    @Override public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos,
                                         Supplier<RandomSource> random, RenderContext context) {
        emit(pos, context.getEmitter(), null);
    }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        if (side != null) return List.of();
        var terrain = SodiumTerrain.current();
        var result = new SodiumTerrain.Quads(terrain, 196);
        emit(terrain == null ? null : terrain.pos, result.editor(library.renderer), result);
        return result;
    }

    private void emit(BlockPos pos, QuadEmitter out, SodiumTerrain.Quads result) {
        for (Mesh part : parts) part.forEach(q -> {
            // A quarter turn crosses several grain tiles. Each piece was cut
            // at the seams offline and tagged with its signed cell offsets.
            int tag = q.tag();
            int tile = pos == null ? 0 : Synapheia.repeatTileIndex(pos.getX() + (byte)(tag >> 8),
                    pos.getY() + (byte)(tag >> 16), pos.getZ() + (byte)(tag >> 24), q.lightFace());
            var sprite = boards[tile];
            out.copyFrom(q).tag(0).spriteBake(sprite, 0);
            if (result == null) out.emit();
            else result.add(out, sprite);
        });
    }
}

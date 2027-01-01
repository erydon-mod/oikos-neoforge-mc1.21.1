package com.oliver.oikos.client;

import com.oliver.oikos.ChairBlock;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;

import java.util.List;
import java.util.function.Supplier;

/** The four rotations are shared across all woods for one resource reload. */
final class ChairModel extends FurnitureModel {
    private final FurnitureMeshes library;
    private final Direction front;
    private final TextureAtlasSprite[] timber, veneer;
    private final List<BakedQuad> inventory;
    final Mesh body;

    ChairModel(BakedModel fallback, FurnitureMeshes library, TextureAtlasSprite[] timber, TextureAtlasSprite[] veneer,
               String design, Direction front, boolean item, boolean upper) {
        wrapped = fallback;
        this.library = library;
        this.front = front;
        this.timber = timber;
        this.veneer = veneer;
        String part = item ? "/icon" : upper ? "/upper" : "/lower";
        body = library.group(design + part)[front.get2DDataValue()];
        inventory = item ? List.copyOf(bake(null, null)) : null;
    }

    @Override
    public boolean isVanillaAdapter() {
        return inventory != null;
    }

    @Override
    public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
        emit(null, null, null, context.getEmitter(), null);
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos,
                               Supplier<RandomSource> random, RenderContext context) {
        emit(world, state, pos, context.getEmitter(), null);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        if (side != null) return List.of();
        if (inventory != null) return inventory;
        return bake(state, SodiumTerrain.current());
    }

    private List<BakedQuad> bake(BlockState state, SodiumTerrain terrain) {
        BlockPos pos = terrain == null ? null : terrain.pos;
        var result = new SodiumTerrain.Quads(terrain, 512);
        emit(terrain == null ? null : terrain.world, state, pos, result.editor(library.renderer), result);
        return result;
    }

    private void emit(BlockAndTintGetter world, BlockState state, BlockPos pos, QuadEmitter out, SodiumTerrain.Quads result) {
        float travel = ChairBlock.travel(state);
        float lateral = ChairBlock.lateral(world, pos, state);
        float dx = front.getStepX() * travel - front.getStepZ() * lateral;
        float dz = front.getStepZ() * travel + front.getStepX() * lateral;
        body.forEach(q -> {
            out.copyFrom(q);
            // Gilt already has atlas UVs from FurnitureMeshes. Only the
            // frame and the contrasting marquetry follow the grain grid.
            TextureAtlasSprite texture = library.palette;
            if (q.tag() != FurnitureMeshes.PALETTE) {
                int tile = pos == null ? 0 : Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), q.lightFace());
                texture = (q.tag() == FurnitureMeshes.INLAY ? veneer : timber)[tile];
                out.spriteBake(texture, 0);
            }
            // Slide the baked piece as a whole, preserving its projected grain.
            if (travel != 0 || lateral != 0) {
                for (int i = 0; i < 4; i++) out.pos(i, q.x(i) + dx, q.y(i), q.z(i) + dz);
            }
            if (result == null) out.emit();
            else result.add(out, texture);
        });
    }
}

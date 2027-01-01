package com.oliver.oikos.client;

import com.oliver.oikos.BlindBlock;
import com.oliver.oikos.JoineryBlock;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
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

/** Neighbours select references to shared static meshes. No entities, timers or rebuilds on tick. */
final class JoineryModel extends FurnitureModel {
    private final FurnitureMeshes library;
    private final BlockState state;
    private final TextureAtlasSprite[] boards, inlay;
    private final Mesh[][] parts;
    private final Mesh modernBack;
    private final List<BakedQuad> icon;
    private final float scale, anchor;
    private final boolean alongX;

    static boolean fittedGothic(BlockState state) {
        return state.getBlock() instanceof JoineryBlock frame
                && frame.form.equals("alcove") && frame.style.equals("gothic");
    }

    JoineryModel(BakedModel fallback, FurnitureMeshes library, BlockState state, boolean item,
                 TextureAtlasSprite[] boards, TextureAtlasSprite[] inlay) {
        wrapped = fallback;
        this.library = library;
        this.boards = boards;
        this.inlay = inlay;
        this.state = state;
        var facing = item ? Direction.NORTH : state.getValue(HorizontalDirectionalBlock.FACING);
        int front = facing.get2DDataValue();
        modernBack = !item && state.getBlock() instanceof JoineryBlock niche
                && niche.form.equals("alcove") && niche.style.equals("modern")
                ? library.group("alcove_modern/single_back")[front] : null;
        scale = JoineryBlock.depth(state) / 8f;
        anchor = item ? .5f : facing.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 0 : 1;
        alongX = facing.getAxis() == Direction.Axis.X;
        if (item && state.getBlock() instanceof JoineryBlock frame) {
            parts = new Mesh[][]{{library.group(frame.style+"_"+frame.form+"/icon")[front]}};
        } else if (state.getBlock() instanceof JoineryBlock frame) {
            int fixed = frame.index(state);
            parts = new Mesh[fixed < 0 ? frame.sections() : 1][];
            for (int i = 0; i < parts.length; i++) {
                int section = fixed < 0 ? i : fixed;
                // The bead spans the original corner and jamb. The fitted
                // library owns the whole section including the curved lining.
                String[] names = fittedGothic(state) ? new String[]{"alcove_gothic/" + section}
                        : frame.meshes(section);
                parts[i] = new Mesh[names.length];
                for (int j = 0; j < names.length; j++) parts[i][j] = library.group(names[j])[front];
            }
        } else {
            String position = item ? "tilted" : state.getValue(BlindBlock.POSITION).getSerializedName();
            parts = new Mesh[][]{{library.group("blind/" + position + "1")[front]},
                    {library.group("blind/" + position + "0")[front]}};
        }
        icon = item ? List.copyOf(bake(null)) : null;
    }

    @Override public boolean isVanillaAdapter() { return icon != null; }
    @Override public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
        emit(null, null, context.getEmitter(), null);
    }
    @Override public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos,
                                         Supplier<RandomSource> random, RenderContext context) {
        emit(world, pos, context.getEmitter(), null);
    }
    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        if (side != null) return List.of();
        return icon != null ? icon : bake(SodiumTerrain.current());
    }

    private List<BakedQuad> bake(SodiumTerrain terrain) {
        var result = new SodiumTerrain.Quads(terrain, 128);
        emit(terrain == null ? null : terrain.world, terrain == null ? null : terrain.pos,
                result.editor(library.renderer), result);
        return result;
    }

    private void emit(BlockAndTintGetter world, BlockPos pos, QuadEmitter out, SodiumTerrain.Quads result) {
        int index = parts.length == 1 ? 0 : state.getBlock() instanceof JoineryBlock frame
                ? frame.index(state,world,pos) : BlindBlock.head(world, pos, state) ? 0 : 1;
        for (Mesh part : parts[index]) part.forEach(q -> {
            // Replace the separate end caps on the backing and curved lining.
            // Every width has exactly one backing per cell, even in the crown.
            if (modernBack != null && q.y(0) < 1f/16 && q.y(0) == q.y(1) && q.y(0) == q.y(2)
                    && q.y(0) == q.y(3) && q.lightFace() == Direction.DOWN) {
                if (part == modernBack) {
                    JoineryBlock.exposedAlcoveBase(world, pos, state).forAllBoxes((x0, y0, z0, x1, y1, z1) ->
                            base(q, pos, out, result, (float)x0, (float)z0, (float)x1, (float)z1));
                }
                return;
            }
            out.copyFrom(q);
            int tag = q.tag();
            if (scale < 1) {
                // Reuse the full arch. Reproject at the physical depth so the
                // revealed edges keep a continuous grain and correct normals.
                out.nominalFace(null);
                for (int i = 0; i < 4; i++) {
                    float x = q.x(i), z = q.z(i);
                    if (alongX) x = anchor + (x - anchor) * scale;
                    else z = anchor + (z - anchor) * scale;
                    out.pos(i, x, q.y(i), z);
                }
                tag = (tag & 255) | FurnitureMeshes.projectBoard(out);
            }
            finish(tag, pos, out, result);
        });
    }

    private void base(QuadView backing, BlockPos pos, QuadEmitter out, SodiumTerrain.Quads result,
                      float x0, float z0, float x1, float z1) {
        // UP measures its vertical texture axis from the opposite end of the block.
        // Reproject each cut from its actual world coordinates to keep the wood grain.
        out.copyFrom(backing);
        out.square(Direction.UP, x0, 1-z1, x1, 1-z0, 1);
        finish(FurnitureMeshes.projectBoard(out), pos, out, result);
        out.copyFrom(backing);
        // Already clipped. A second cull against just the narrow back of the niche
        // could hide the exposed underside when a high stair covers that back.
        out.square(Direction.DOWN, x0, z0, x1, z1, 0).cullFace(null);
        finish(FurnitureMeshes.projectBoard(out), pos, out, result);
    }

    private void finish(int tag, BlockPos pos, QuadEmitter out, SodiumTerrain.Quads result) {
        int tile = pos == null ? 0 : Synapheia.repeatTileIndex(pos.getX() + (byte)(tag >> 8),
                pos.getY() + (byte)(tag >> 16), pos.getZ() + (byte)(tag >> 24), out.lightFace());
        var sprite = ((tag & 255) == FurnitureMeshes.INLAY ? inlay : boards)[tile];
        out.tag(0);
        out.spriteBake(sprite, 0);
        if (result == null) out.emit();
        else result.add(out, sprite);
    }
}

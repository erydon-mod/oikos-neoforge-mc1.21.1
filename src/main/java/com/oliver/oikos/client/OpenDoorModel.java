package com.oliver.oikos.client;

import com.oliver.oikos.BookshelfDoorBlock;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.model.ModelHelper;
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

/** Frame and outward-swinging bookcases. Interior blocks add no geometry. */
final class OpenDoorModel extends FurnitureModel {
    private static final int ALL = BookshelfDoorBlock.LEFT | BookshelfDoorBlock.RIGHT
            | BookshelfDoorBlock.TOP | BookshelfDoorBlock.BOTTOM;
    private final BookshelfModel.Panels[] frame;
    private final DoorLeaves leaves;
    private final List<List<BakedQuad>> preview;

    OpenDoorModel(BakedModel model, Renderer renderer, TextureAtlasSprite[] tiles, DoorLeaves leaves) {
        this(model, renderer == null ? null : BookshelfModel.bakeCabinet(model, renderer, tiles, true), leaves);
    }

    OpenDoorModel(BakedModel model, BookshelfModel.Panels[] frame, DoorLeaves leaves) {
        wrapped = model;
        this.frame = frame;
        this.leaves = leaves;
        preview = BookshelfModel.preview(model);
    }

    @Override
    public boolean isVanillaAdapter() {
        return frame == null;
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos,
                               Supplier<RandomSource> random, RenderContext context) {
        emit(world, state, pos, context.getEmitter());
    }

    private void emit(BlockAndTintGetter world, BlockState state, BlockPos pos, QuadEmitter out) {
        int mask = world == null || pos == null || state == null ? ALL
                : BookshelfDoorBlock.frameMask(state, world, pos);
        if (mask == 0) return;
        // The JSON frame is rotated to the swing side. The leaf builder
        // accepts the original mask relative to each saved block's facing.
        boolean reversed = state != null && state.getValue(BookshelfDoorBlock.SWING_BACK);
        emitFrame(out, pos, reversed ? BookshelfDoorBlock.reversed(mask) : mask);
        if (pos != null && state != null && leaves != null && DoorAnimations.moving(pos, state) == null) {
            leaves.emit(out, state, pos, mask);
        }
    }

    void emitFrame(QuadEmitter out, BlockPos pos, int mask) {
        BookshelfModel.emitPanels(frame, out, pos, ALL ^ mask);
    }

    Mesh movingLeaf(Renderer renderer, BlockState open, BlockPos pos, int mask) {
        var builder = renderer.meshBuilder();
        leaves.emit(builder.getEmitter(), open, pos, mask);
        return builder.build();
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction face, RandomSource random) {
        var terrain = state == null || frame == null ? null : SodiumTerrain.current();
        if (terrain == null) return preview.get(ModelHelper.toFaceIndex(face));
        if (face != null) return List.of();
        return BookshelfModel.vanilla(terrain, state, out -> emit(terrain.world, state, terrain.pos, out));
    }
}

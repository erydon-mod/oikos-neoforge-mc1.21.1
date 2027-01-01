package com.oliver.oikos.client;

import com.oliver.oikos.CorniceBlock;
import com.oliver.oikos.CorniceBlock.Turn;
import com.oliver.oikos.PanellingBlock;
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

/** Three mitred profiles, shared between woods and assembled at terrain build time. */
final class CorniceModel extends FurnitureModel {
    private final FurnitureMeshes library;
    private final TextureAtlasSprite[] timber, veneer;
    private final Mesh[] straight, inner, outer, extension, left, right;
    private final Mesh[] key, shortKey, leftKey, rightKey;

    CorniceModel(BakedModel fallback, FurnitureMeshes library, String style, TextureAtlasSprite[] timber, TextureAtlasSprite[] veneer) {
        wrapped = fallback;
        this.library = library;
        this.timber = timber;
        this.veneer = veneer;
        straight = library.group(style + "/straight");
        inner = library.group(style + "/inner");
        outer = library.group(style + "/outer");
        extension = library.group(style + "/extension");
        left = library.group(style + "/left");
        right = library.group(style + "/right");
        key = library.group("key");
        shortKey = library.group("key_extension");
        leftKey = library.group("key_left");
        rightKey = library.group("key_right");
    }

    @Override public boolean isVanillaAdapter() { return false; }

    @Override
    public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos, Supplier<RandomSource> random,
                               RenderContext context) {
        new Course(world, state, pos, context.getEmitter(), null).emit();
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        var terrain = SodiumTerrain.current();
        if (terrain == null || state == null) return wrapped.getQuads(state, side, random);
        if (side != null) return List.of();
        var result = new SodiumTerrain.Quads(terrain, 192);
        new Course(terrain.world, state, terrain.pos, result.editor(library.renderer), result).emit();
        return result;
    }

    private final class Course {
        private final BlockAndTintGetter world;
        private final BlockState state;
        private final BlockPos pos;
        private final QuadEmitter out;
        private final SodiumTerrain.Quads result;

        Course(BlockAndTintGetter world, BlockState state, BlockPos pos, QuadEmitter out, SodiumTerrain.Quads result) {
            this.world = world;
            this.state = state;
            this.pos = pos;
            this.out = out;
            this.result = result;
        }

        void emit() {
            var fit = CorniceBlock.layout(world, pos, state);
            Direction a = fit.front(), b = fit.cross();
            var body = switch (fit.turn()) {
                case STRAIGHT -> straight;
                case INNER -> inner;
                case OUTER -> outer;
            };
            float dx = -(a.getStepX()*fit.inset() + b.getStepX()*fit.crossInset()) / 8f;
            float dz = -(a.getStepZ()*fit.inset() + b.getStepZ()*fit.crossInset()) / 8f;
            draw(body, a, dx, dz, 0);
            if (fit.turn() != Turn.OUTER) {
                finish(a, true, fit.inset(), fit.crossInset(), dx, dz);
                if (fit.turn() == Turn.INNER) finish(b, false, fit.crossInset(), fit.inset(), dx, dz);
                else cap(a, false, fit.inset(), keyDepth(a));
            } else {
                cap(a, false, 0, 0);
                cap(b, true, 0, 0);
            }
        }

        private float keyDepth(Direction front) {
            var wall = world.getBlockState(pos.relative(front.getOpposite()));
            return PanellingBlock.panelFace(wall, front) != null
                    ? PanellingBlock.recess(8.3f/64, wall.getValue(PanellingBlock.LAYERS), false) : 0;
        }

        // Translating the mitre into the panel recess leaves a short gap along
        // each arm. One repeat of the ornament spans exactly one panel layer.
        private void finish(Direction front, boolean start, int inset, int count, float dx, float dz) {
            float depth = keyDepth(front);
            if (depth > 0) draw(key, front, dx, dz, depth);
            var axis = front.getClockWise();
            for (int i = 0; i < count; i++) {
                float offset = (start ? -i : i - 7) / 8f;
                float x = offset * axis.getStepX() - inset * front.getStepX() / 8f;
                float z = offset * axis.getStepZ() - inset * front.getStepZ() / 8f;
                draw(extension, front, x, z, 0);
                if (depth > 0) draw(shortKey, front, x, z, depth);
            }
            cap(front, start, inset, depth);
        }

        private void cap(Direction front, boolean start, int inset, float depth) {
            var side = start ? front.getClockWise() : front.getCounterClockWise();
            var at = pos.relative(side);
            var next = world.getBlockState(at);
            if (next.is(state.getBlock())) {
                var facing = next.getValue(CorniceBlock.FACING);
                if (facing != front.getOpposite() && PanellingBlock.insetEighths(world, at, front) == inset) return;
            }
            float x = -inset * front.getStepX() / 8f, z = -inset * front.getStepZ() / 8f;
            draw(start ? left : right, front, x, z, 0);
            if (depth > 0) draw(start ? leftKey : rightKey, front, x, z, depth);
        }

        private void draw(Mesh[] parts, Direction front, float x, float z, float depth) {
            int fx = front.getStepX(), fz = front.getStepZ();
            boolean shortRun = parts == extension || parts == shortKey;
            parts[front.get2DDataValue()].forEach(q -> {
                var face = q.lightFace();
                int tile = Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), face);
                TextureAtlasSprite sprite = (q.tag() == FurnitureMeshes.INLAY ? veneer : timber)[tile];
                out.copyFrom(q);
                if (x != 0 || z != 0 || depth > 0) {
                    for (int i = 0; i < 4; i++) {
                        float u = q.x(i), v = q.z(i);
                        if (depth > 0) {
                            // The tongue disappears into the carving. Reflect its
                            // underside UVs at the wall so they never leave the tile.
                            if (.5f + (u-.5f)*fx + (v-.5f)*fz < 0) {
                                u += (9f/64 - depth) * fx;
                                v += (9f/64 - depth) * fz;
                            }
                        }
                        // Each one-eighth return samples its own portion of the
                        // board, keeping the grain continuous along the run.
                        if (shortRun || depth > 0) {
                            float a = u + (shortRun && fx == 0 ? x : 0);
                            float b = v + (shortRun && fz == 0 ? z : 0);
                            if (depth > 0) {
                                a = 1 - Math.abs(1 - Math.abs(a));
                                b = 1 - Math.abs(1 - Math.abs(b));
                            }
                            out.uv(i, 16 * Synapheia.u(face, a, b), 16 * Synapheia.v(face, q.y(i), b));
                        }
                        out.pos(i, u+x, q.y(i), v+z);
                    }
                }
                out.spriteBake(sprite, 0);
                if (result == null) out.emit();
                else result.add(out, sprite);
            });
        }
    }
}

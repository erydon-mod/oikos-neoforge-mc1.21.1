package com.oliver.oikos.client;

import com.oliver.oikos.CorniceBlock;
import com.oliver.oikos.PanellingBlock;
import com.oliver.oikos.PanellingBlock.Part;
import com.oliver.oikos.client.PanellingMeshes.Bay;
import com.oliver.oikos.client.PanellingMeshes.Head;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** A lining is a static terrain mesh. Each block owns exactly half of a shared stile. */
final class PanellingModel extends FurnitureModel {
    private final PanellingMeshes library;
    private final TextureAtlasSprite[] timber, veneer;
    private final Direction front, left;
    private final Bay[][] courses;
    final Mesh body;
    private final List<BakedQuad> coffer;

    // Only the underside relief belongs to the lining. The slab shell already
    // supplies its own back and four sawn ends. Never copy a light fitting.
    static List<BakedQuad> carving(BakedModel board) {
        if (board == null) return List.of();
        var cuts = new ArrayList<BakedQuad>();
        var random = RandomSource.create(0);
        for (int face = -1; face < SIDES.length; face++) {
            for (var quad : board.getQuads(null, face < 0 ? null : SIDES[face], random)) {
                int[] data = quad.getVertices();
                int stride = data.length / 4;
                boolean backing = false;
                for (int i = 1; i < data.length; i += stride) {
                    if (Float.intBitsToFloat(data[i]) >= 1) backing = true;
                }
                if (!backing) cuts.add(quad);
            }
        }
        return List.copyOf(cuts);
    }

    PanellingModel(BakedModel fallback, PanellingMeshes library, TextureAtlasSprite[] timber, TextureAtlasSprite[] veneer,
                   String style, Direction front, PanellingBlock.Part part, List<BakedQuad> coffer) {
        wrapped = fallback;
        this.library = library;
        this.coffer = coffer;
        this.timber = timber;
        this.veneer = veneer;
        this.front = front;
        left = front.getClockWise();
        courses = library.courses(style);
        body = courses[part.ordinal()][front.get2DDataValue()].body();
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos,
                               Supplier<RandomSource> random, RenderContext context) {
        emit(world, state, pos, context.getEmitter(), null);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        if (state == null) return wrapped.getQuads(null, side, random);
        if (side != null) return List.of();
        var terrain = SodiumTerrain.current();
        var result = new SodiumTerrain.Quads(terrain, 512);
        emit(terrain == null ? null : terrain.world, state, terrain == null ? null : terrain.pos,
                result.editor(library.renderer), result);
        return result;
    }

    private static Head head(BlockAndTintGetter world, BlockPos pos, Direction face, boolean flush, Head fitted) {
        var next = pos.relative(face);
        var neighbour = world.getBlockState(next);
        if (flush && neighbour.isSolidRender(world, next)) return Head.HIDDEN;
        if (fitted == Head.NORMAL) return Head.NORMAL;
        // At a thin inside turn the last part of the return is carried by
        // the diagonally adjacent cornice. The crossing panel gives its direction.
        boolean diagonal = neighbour.getBlock() instanceof PanellingBlock;
        if (diagonal) {
            if (!PanellingBlock.singleWall(neighbour)) return Head.NORMAL;
            var across = neighbour.getValue(PanellingBlock.FACING);
            if (across.getAxis() == face.getAxis() || neighbour.getValue(PanellingBlock.LAYERS) == 8) return Head.NORMAL;
            next = next.relative(across);
            neighbour = world.getBlockState(next);
        }
        if (neighbour.getBlock() instanceof CorniceBlock) {
            var fit = CorniceBlock.layout(world, next, neighbour);
            if (fit.turn() == CorniceBlock.Turn.INNER && (fit.front() == face || fit.cross() == face)) return fitted;
            if (!diagonal && fit.turn() == CorniceBlock.Turn.STRAIGHT && fit.front() == face) return fitted;
        }
        return Head.NORMAL;
    }

    // Both Indigo / Indium and the Sodium 0.5 worker use the same board selection.
    private void emit(BlockAndTintGetter world, BlockState state, BlockPos pos, QuadEmitter out, SodiumTerrain.Quads result) {
        if (!PanellingBlock.singleWall(state)) {
            new Shell(world, pos, state, out, result).draw();
            return;
        }
        boolean join = world != null && pos != null;
        var covered = front.getOpposite();
        var part = join ? PanellingBlock.profile(world, pos, state, covered) : PanellingBlock.storedPart(state);
        var bay = courses[part.ordinal()][front.get2DDataValue()];
        boolean inlay = join && (part == Part.BOTTOM || part == Part.MIDDLE)
                ? PanellingBlock.inlay(world, pos, state, covered) : PanellingBlock.inlay(state);
        Consumer<QuadView> draw = q -> {
            boolean accent = q.tag() == FurnitureMeshes.INLAY;
            if (accent && !inlay) return;
            out.copyFrom(q);
            finish(pos, out, result, accent);
        };
        int layers = state.getValue(PanellingBlock.LAYERS);
        boolean l = join && Synapheia.joinsPanel(world, pos.relative(left), state, covered, part);
        boolean r = join && Synapheia.joinsPanel(world, pos.relative(left.getOpposite()), state, covered, part);
        // The anchored face always touches a cell boundary. The growing
        // face only reaches its neighbour once the panel is eight layers deep.
        Head back = join ? head(world, pos, covered, true, bay.fitted()) : Head.NORMAL;
        Head face = join ? head(world, pos, front, layers == 8, bay.fitted()) : Head.NORMAL;
        library.sized(bay.body(), front, layers, face, back).forEach(draw);
        library.sized(l ? bay.joinLeft() : bay.left(), front, layers, face, back).forEach(draw);
        library.sized(r ? bay.joinRight() : bay.right(), front, layers, face, back).forEach(draw);
    }

    private void finish(BlockPos pos, QuadEmitter out, SodiumTerrain.Quads result, boolean accent) {
        int tile = pos == null ? 0 : Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), out.lightFace());
        TextureAtlasSprite texture = (accent ? veneer : timber)[tile];
        out.spriteBake(texture, 0);
        if (result == null) out.emit();
        else result.add(out, texture);
    }

    private static final Direction[] SIDES = Direction.values();

    /**
     * A union of slabs has at most one rectangular opening. Emit the six
     * outside surfaces and the visible lining of that opening separately.
     * This avoids coincident end caps where two or three boards overlap.
     * Walls use vertical courses. Top and bottom boards use the matching coffer.
     */
    private final class Shell implements Consumer<QuadView> {
        private final BlockAndTintGetter world;
        private final BlockPos pos;
        private final BlockState state;
        private final QuadEmitter out;
        private final SodiumTerrain.Quads result;
        private final int mask, layers;
        private final float thickness;
        private final boolean full, join;
        private Direction face;
        private float edge, x0, y0, width, height, minY, maxY;
        private boolean inlay;
        private Head fit;

        Shell(BlockAndTintGetter world, BlockPos pos, BlockState state, QuadEmitter out, SodiumTerrain.Quads result) {
            this.world = world;
            this.pos = pos;
            this.state = state;
            this.out = out;
            this.result = result;
            mask = PanellingBlock.faceMask(state);
            layers = state.getValue(PanellingBlock.LAYERS);
            thickness = layers / 8f;
            full = layers == 8 || layers >= 4 && (mask & (mask >> 1) & 0x15) != 0;
            join = world != null && pos != null;
        }

        private boolean has(Direction side) {
            return (mask & PanellingBlock.bit(side)) != 0;
        }

        private boolean decorated(Direction side) {
            return has(side) || layers == 8 && has(side.getOpposite());
        }

        void draw() {
            for (var side : SIDES) {
                face = side;
                edge = 0;
                boolean vertical = face.getAxis().isVertical();
                Direction x = vertical ? Direction.EAST : face.getClockWise();
                Direction y = vertical ? (face == Direction.UP ? Direction.SOUTH : Direction.NORTH) : Direction.UP;
                var next = join ? pos.relative(side) : null;
                var neighbour = join ? world.getBlockState(next) : null;
                if (!join || !neighbour.isSolidRender(world, next)) {
                    if (decorated(face)) {
                        lining(has(face) ? face : face.getOpposite(), x, y, false);
                    } else {
                        ends(x, y, neighbour);
                    }
                }
                if (!full && mask != 63 && has(side.getOpposite())) {
                    edge = 1 - thickness;
                    lining(side.getOpposite(), x, y, true);
                }
            }
        }

        private float trim(Direction side) {
            return has(side) ? thickness : 0;
        }

        // A joined stile or rail has no cap. Spanning the entire footprint
        // here would put a thin shelf across each recessed panel seam.
        private void ends(Direction x, Direction y, BlockState neighbour) {
            if (full) {
                if (!join || !PanellingBlock.matches(state, neighbour)) flat(0, 0, 1, 1);
                return;
            }
            var lowX = x.getOpposite();
            var bottom = y.getOpposite();
            float low = trim(bottom), high = 1 - trim(y);
            if (cap(bottom, neighbour)) flat(0, 0, 1, low);
            if (cap(y, neighbour)) flat(0, high, 1, 1);
            if (cap(lowX, neighbour)) flat(0, low, trim(lowX), high);
            if (cap(x, neighbour)) flat(1 - trim(x), low, 1, high);
        }

        private boolean cap(Direction covered, BlockState neighbour) {
            if (!has(covered)) return false;
            if (!join || !PanellingBlock.matchesFace(state, neighbour, covered)) return true;
            var part = PanellingBlock.profile(world, pos, state, covered);
            if (face == Direction.UP) return !part.hasAbove();
            if (face == Direction.DOWN) return !part.hasBelow();
            return part != PanellingBlock.profile(world, pos.relative(face), neighbour, covered);
        }

        // Turn the ceiling over for the upper surface. Both faces share a
        // solid core even at 1/8. Reduce recess depth only on the thinner boards.
        private void coffer(Direction x, Direction y, boolean inside) {
            var west = x.getOpposite();
            var bottom = y.getOpposite();
            float a = inside ? trim(west) : 0, b = inside ? trim(bottom) : 0;
            float c = inside ? 1 - trim(x) : 1, d = inside ? 1 - trim(y) : 1;
            float l = a + margin(west, inside, !decorated(west));
            float r = c - margin(x, inside, !decorated(x));
            float low = b + margin(bottom, inside, !decorated(bottom));
            float high = d - margin(y, inside, !decorated(y));
            rim(a, b, c, d, l, low, r, high);
            float scale = Math.min(1f, layers * .3125f);
            boolean contrast = !state.hasProperty(PanellingBlock.INLAY) || PanellingBlock.inlay(state);
            for (var quad : coffer) {
                boolean accent = contrast && quad.getSprite() == veneer[0];
                int[] data = quad.getVertices();
                out.cullFace(null).nominalFace(null).material(library.timber).lightmap(0, 0, 0, 0)
                        .tag(accent ? FurnitureMeshes.INLAY : FurnitureMeshes.WOOD)
                        .color(-1, -1, -1, -1).colorIndex(-1);
                for (int i = 0; i < 4; i++) {
                    int v = i * (data.length / 4);
                    float u = Float.intBitsToFloat(data[v]);
                    float cut = Float.intBitsToFloat(data[v + 1]);
                    float z = Float.intBitsToFloat(data[v + 2]);
                    vertex(i, l + (r - l) * u, low + (high - low) * (1 - z), edge + scale * cut);
                }
                FurnitureMeshes.finishFace(out, true);
                finish(pos, out, result, accent);
            }
        }

        private void lining(Direction covered, Direction x, Direction y, boolean inside) {
            if (face.getAxis().isVertical() && !coffer.isEmpty()) {
                coffer(x, y, inside);
                return;
            }
            var part = join ? PanellingBlock.profile(world, pos, state, covered) : Part.SINGLE;
            var bay = courses[part.ordinal()][Direction.NORTH.get2DDataValue()];
            fit = join && face.getAxis().isHorizontal() ? head(world, pos, face, false, bay.fitted()) : Head.NORMAL;
            inlay = join ? PanellingBlock.inlay(world, pos, state, covered) : PanellingBlock.inlay(state);
            var lowX = x.getOpposite();
            var lowY = y.getOpposite();
            boolean l = join && !decorated(x) && Synapheia.joinsPanel(world, pos.relative(x), state, covered, part);
            boolean r = join && !decorated(lowX) && Synapheia.joinsPanel(world, pos.relative(lowX), state, covered, part);
            float a = inside ? trim(lowX) : 0, b = inside ? trim(lowY) : 0;
            float c = inside ? 1-trim(x) : 1, d = inside ? 1-trim(y) : 1;
            x0 = a + margin(lowX, inside, r);
            minY = b + margin(lowY, inside, part.hasBelow());
            float x1 = c - margin(x, inside, l);
            maxY = d - margin(y, inside, part.hasAbove());
            width = x1 - x0;
            // Keep every crown and skirting step level with the adjoining
            // straight run. Only a perpendicular slab can shorten the panel.
            boolean shortened = decorated(lowY) || decorated(y);
            y0 = shortened ? minY : 0;
            height = shortened ? maxY - minY : 1;
            rim(a, b, c, d, x0, minY, x1, maxY);
            bay.body().forEach(this);
            (l ? bay.joinLeft() : bay.left()).forEach(this);
            (r ? bay.joinRight() : bay.right()).forEach(this);
        }

        // On the outer corner reserve enough solid timber for both carvings.
        // A thin lip closes free edges. Continuous runs need neither lip nor cap.
        private float margin(Direction side, boolean inside, boolean joined) {
            if (joined) return 0;
            if (!decorated(side)) return 1/1024f;
            return inside ? 0 : Math.min(thickness / 2, 9/64f);
        }

        private void rim(float a, float b, float c, float d, float left, float bottom, float right, float top) {
            flat(a, b, c, bottom);
            flat(a, top, c, d);
            flat(a, bottom, left, top);
            flat(right, bottom, c, top);
        }

        private void flat(float a, float b, float c, float d) {
            if (a >= c || b >= d) return;
            // Sodium reuses the editor across blocks. Clear a previous
            // fitting's light, culling and material on these new end caps.
            out.cullFace(null).nominalFace(null).material(library.timber).lightmap(0, 0, 0, 0)
                    .tag(FurnitureMeshes.WOOD).color(-1, -1, -1, -1).colorIndex(-1);
            vertex(0, a, b, edge);
            vertex(1, a, d, edge);
            vertex(2, c, d, edge);
            vertex(3, c, b, edge);
            FurnitureMeshes.finishFace(out, true);
            finish(pos, out, result, false);
        }

        @Override public void accept(QuadView q) {
            boolean accent = q.tag() == FurnitureMeshes.INLAY;
            if (accent && !inlay) return;
            int back = 0;
            boolean recessed = false;
            for (int i = 0; i < 4; i++) {
                float z = q.z(i);
                if (z == 1) back++;
                else if (z > .75f) recessed = true;
            }
            // A flush end has no return left once folded onto the rim.
            if (back != 0 && !recessed) return;
            out.copyFrom(q).nominalFace(null);
            for (int i = 0; i < 4; i++) {
                // Bringing the back to the near plane turns the sawn end
                // towards the recess. Keep its original vertex order.
                float cut = q.z(i) == 1 ? 0 : PanellingBlock.recess(q.z(i) - .75f, layers, accent);
                float y = Math.max(minY, Math.min(maxY, y0 + height*fit.fit(q.y(i))));
                vertex(i, x0 + width*q.x(i), y, edge + cut);
            }
            FurnitureMeshes.finishFace(out, true);
            finish(pos, out, result, accent);
        }

        private void vertex(int i, float x, float y, float depth) {
            switch (face) {
                case NORTH -> out.pos(i, x, y, depth);
                case SOUTH -> out.pos(i, 1-x, y, 1-depth);
                case EAST -> out.pos(i, 1-depth, y, x);
                case WEST -> out.pos(i, depth, y, 1-x);
                case UP -> out.pos(i, x, 1-depth, y);
                case DOWN -> out.pos(i, x, depth, 1-y);
            }
        }
    }
}

package com.oliver.oikos.client;

import com.oliver.oikos.BookshelfDoorBlock;
import com.oliver.oikos.DoorSwing;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.MeshBuilder;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.model.ModelHelper;
import net.fabricmc.fabric.api.renderer.v1.model.SpriteFinder;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** One model per cabinet orientation. The Fabric path emits pre-baked meshes directly. */
final class BookshelfModel extends FurnitureModel {
    // Also the temporary tint indices on the two removable supports, seen from the front.
    private static final int LEFT = 1;
    private static final int RIGHT = 2;
    private static final int ABOVE = 4;
    private static final int BELOW = 8;
    private static final int EDGE_LEFT = 16;
    private static final int EDGE_RIGHT = 32;
    private static final int PULL = 64;
    private static final Synapheia.BookPair END_BOOKS = new Synapheia.BookPair(Synapheia.LAYOUTS, Synapheia.LAYOUTS);
    private static final float STEP = 2 / 64f;
    private static final Direction[] FACES = Direction.values();
    private static final ThreadLocal<BlockPos.MutableBlockPos> PROBE = ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);
    private final Direction front;
    private final Direction back;
    private final Direction left;
    private final Bank frontBooks;
    private final Bank backBooks;
    private final Panels[] cabinet;
    private final Mesh pull;
    private final List<List<BakedQuad>> preview;

    BookshelfModel(BakedModel frame, Direction front, Renderer renderer, TextureAtlasSprite[] tiles, Bank frontBooks, Bank backBooks) {
        this(frame, front, renderer, tiles, frontBooks, backBooks, null);
    }

    BookshelfModel(BakedModel frame, Direction front, Renderer renderer, TextureAtlasSprite[] tiles,
                   Bank frontBooks, Bank backBooks, BakedModel handle) {
        this(frame, front, frontBooks, backBooks,
                renderer == null ? null : bakeCabinet(frame, renderer, tiles, false), bakePull(handle, renderer));
    }

    BookshelfModel(BakedModel frame, Direction front, Bank frontBooks, Bank backBooks, Panels[] cabinet, Mesh pull) {
        wrapped = frame;
        this.front = front;
        this.back = front.getOpposite();
        this.left = front.getClockWise();
        this.frontBooks = frontBooks;
        this.backBooks = backBooks;
        this.cabinet = cabinet;
        this.pull = pull;
        preview = backBooks == null ? preview(frame, frontBooks.books[0].model)
                : preview(frame, frontBooks.books[0].model, backBooks.books[1].model);
    }

    @Override
    public boolean isVanillaAdapter() {
        return cabinet == null;
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos,
                               Supplier<RandomSource> random, RenderContext context) {
        emit(world, state, pos, context.getEmitter(), context);
    }

    private void emit(BlockAndTintGetter world, BlockState state, BlockPos pos, QuadEmitter out, RenderContext context) {
        if (pos == null || world == null) {
            for (Panels panels : cabinet) panels.emit(out, 0, 0);
            frontBooks.books[0].emit(out, false);
            if (backBooks != null) backBooks.books[1].emit(out, false);
            if (pull != null && state != null && state.getBlock() instanceof BookshelfDoorBlock) pull.outputTo(out);
            return;
        }
        // A closing cell already has its closed collision state. Leave only
        // the frame in terrain until the last moving leaf has come to rest.
        if (state != null && state.getBlock() instanceof BookshelfDoorBlock) {
            OpenDoorModel moving = DoorAnimations.moving(pos, state);
            if (moving != null) {
                moving.emitFrame(out, pos, BookshelfDoorBlock.frameMask(state, world, pos));
                return;
            }
        }
        int joins = connections(world, state, pos);
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        emitPanels(cabinet, out, pos, joins & 15);
        // A shallow jamb no longer covers the entire side of a neighbouring
        // full shelf. Keep the end grain behind its slim finishing book.
        if ((joins & EDGE_LEFT) != 0) emitEnd(out, pos, left, LEFT);
        if ((joins & EDGE_RIGHT) != 0) emitEnd(out, pos, left.getOpposite(), RIGHT);
        if (pull != null && (joins & PULL) != 0) pull.outputTo(out);
        Synapheia.BookPair pair = Synapheia.books(x, y, z);
        int phase = Synapheia.rowPhase(x, y, z);
        // A neighbour can leave a side view into a joined bay, even behind a solid wall.
        var leftEdge = (joins & LEFT) == 0 ? null : (joins & EDGE_LEFT) != 0 ? END_BOOKS : joint(pos, left);
        var rightEdge = (joins & RIGHT) == 0 ? null : (joins & EDGE_RIGHT) != 0 ? END_BOOKS : joint(pos, left.getOpposite());
        boolean open = leftEdge != null || rightEdge != null;
        boolean lower = (joins & BELOW) != 0;
        if (open || visible(world, pos, front, context)) {
            frontBooks.emit(out, pair.front(), phase, front, leftEdge, rightEdge, lower);
        }
        // The shallow leaf has a continuous polished rear board in its
        // frame mesh. Only the full-depth shelves have a second bank.
        if (backBooks != null && (open || visible(world, pos, back, context))) {
            backBooks.emit(out, pair.back(), phase, back, rightEdge, leftEdge, lower);
        }
    }

    private void emitEnd(QuadEmitter out, BlockPos pos, Direction side, int end) {
        int tile = Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), side);
        for (Panel part : cabinet[side.get3DDataValue()].parts) {
            if (part.end == end) part.heights[0][tile].outputTo(out);
        }
        // The narrow binding takes the place of the normal upright. Its outside
        // board is back-face culled from inside the bay. Reuse the opposite end
        // with the right winding and projected grain, flush behind the books.
        Direction inside = side.getOpposite();
        int innerTile = Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), inside);
        for (Panel part : cabinet[inside.get3DDataValue()].parts) {
            if (part.end != (end == LEFT ? RIGHT : LEFT)) continue;
            part.heights[0][innerTile].forEach(q -> {
                out.copyFrom(q).cullFace(null);
                for (int i = 0; i < 4; i++) {
                    out.pos(i, q.x(i) + side.getStepX(), q.y(i), q.z(i) + side.getStepZ());
                }
                out.emit();
            });
        }
    }

    private static Synapheia.BookPair joint(BlockPos pos, Direction end) {
        int x = pos.getX() + Math.min(0, end.getStepX());
        int z = pos.getZ() + Math.min(0, end.getStepZ());
        return Synapheia.joint(x, pos.getY(), z);
    }

    // The closed panel has one discreet pull on the same physical jamb across reversed blocks.
    static Direction pullFacing(Direction front) {
        return front.getAxis() == Direction.Axis.Z ? Direction.NORTH : Direction.EAST;
    }

    // Read the render view at each rebuild. There is no world cache or saved connection state.
    private int connections(BlockAndTintGetter world, BlockState state, BlockPos pos) {
        if (world == null || state == null || !state.hasProperty(HorizontalDirectionalBlock.FACING)) {
            return 0;
        }
        BlockPos.MutableBlockPos probe = PROBE.get();
        boolean above = joins(state, world.getBlockState(probe.setWithOffset(pos, Direction.UP)));
        BlockState down = world.getBlockState(probe.setWithOffset(pos, Direction.DOWN));
        boolean below = joins(state, down);
        BlockState a = world.getBlockState(probe.setWithOffset(pos, left));
        BlockState b = world.getBlockState(probe.setWithOffset(pos, left.getOpposite()));
        int mask = (above ? ABOVE : 0) | (below ? BELOW : 0);
        mask |= end(world, state, a, probe.setWithOffset(pos, left), above, below, LEFT, EDGE_LEFT);
        mask |= end(world, state, b, probe.setWithOffset(pos, left.getOpposite()), above, below, RIGHT, EDGE_RIGHT);
        if (state.getBlock() instanceof BookshelfDoorBlock && !continues(state, down)
                && !continues(state, pullFacing(front) == front ? b : a)) {
            mask |= PULL;
        }
        return mask;
    }

    private static boolean continues(BlockState state, BlockState other) {
        return BookshelfDoorBlock.samePanel(state, other) && !BookshelfDoorBlock.isOpen(other);
    }

    // Only the door supplies a jamb. The adjacent shelf finishes with a slim
    // whole volume, so opening the panel never leaves a split spine exposed.
    private int end(BlockAndTintGetter world, BlockState state, BlockState other, BlockPos.MutableBlockPos neighbour,
                    boolean above, boolean below, int side, int narrow) {
        if (!joins(state, other)) return 0;
        if (!other.is(state.getBlock())) {
            return other.getBlock() instanceof BookshelfDoorBlock ? side | narrow : 0;
        }
        if (BookshelfDoorBlock.isOpen(other)) return 0;
        // Opposing shallow cases occupy different planes. Keep both end
        // boards rather than leaving two disconnected halves of a binding.
        if (state.getBlock() instanceof BookshelfDoorBlock && other.getValue(HorizontalDirectionalBlock.FACING) != front) return 0;
        // Keep the end at a step if the two half-books would be at different heights.
        return above == joins(state, world.getBlockState(neighbour.move(Direction.UP)))
                && below == joins(state, world.getBlockState(neighbour.move(Direction.DOWN, 2))) ? side : 0;
    }

    private boolean joins(BlockState state, BlockState other) {
        if (other == null) return false;
        Block block = state.getBlock();
        return (other.is(block)
                || block instanceof BookshelfDoorBlock door && door.matches(other.getBlock())
                || other.getBlock() instanceof BookshelfDoorBlock neighbour && neighbour.matches(block))
                && other.getValue(HorizontalDirectionalBlock.FACING).getAxis() == front.getAxis();
    }

    private static boolean visible(BlockAndTintGetter world, BlockPos pos, Direction side, RenderContext context) {
        if (world == null || context != null && (context.hasTransform() || !context.isFaceCulled(side))) {
            return true;
        }
        // A matching rim can hide the cabinet edges but still leave its recessed books visible.
        BlockPos neighbour = PROBE.get().setWithOffset(pos, side);
        BlockState adjacent = world.getBlockState(neighbour);
        return adjacent == null || !Block.isShapeFullBlock(adjacent.getFaceOcclusionShape(world, neighbour, side.getOpposite()));
    }

    // Positionless callers (e.g. structure previews) get the same bank count as placed blocks.
    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction face, RandomSource random) {
        var terrain = state == null || cabinet == null ? null : SodiumTerrain.current();
        if (terrain == null) return preview.get(ModelHelper.toFaceIndex(face));
        if (face != null) return List.of();
        return vanilla(terrain, state, out -> emit(terrain.world, state, terrain.pos, out, null));
    }

    // Sodium 0.5 without Indium requests six directional lists, then a single
    // unculled list. Emit once, applying the original cull faces ourselves.
    static List<BakedQuad> vanilla(SodiumTerrain terrain, BlockState state, Consumer<QuadEmitter> emit) {
        var atlas = Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS);
        var finder = SpriteFinder.get(atlas);
        if (terrain.preview) {
            // Indium meshes require an emitter from their own renderer. Keep the
            // exposed sides of shelves whose neighbours the cutaway omits.
            var builder = OikosClient.meshRenderer().meshBuilder();
            emit.accept(builder.getEmitter());
            var quads = new SodiumTerrain.Quads(terrain, 192);
            builder.build().forEach(q -> quads.add(q, finder.find(q)));
            return quads;
        }
        int hidden = 0;
        for (Direction side : FACES) {
            if (!Block.shouldRenderFace(state, terrain.world, terrain.pos, side, PROBE.get().setWithOffset(terrain.pos, side))) {
                hidden |= 1 << side.get3DDataValue();
            }
        }
        var result = new SodiumTerrain.Quads(terrain, 192);
        emit.accept(new SodiumTerrain.ShelfEmitter(finder, result, hidden));
        return result;
    }

    static List<List<BakedQuad>> preview(BakedModel... parts) {
        List<List<BakedQuad>> lists = new ArrayList<>();
        RandomSource random = RandomSource.create(0);
        for (int i = 0; i <= ModelHelper.NULL_FACE_ID; i++) {
            List<BakedQuad> quads = new ArrayList<>();
            for (BakedModel part : parts) {
                for (BakedQuad q : part.getQuads(null, ModelHelper.faceFromIndex(i), random)) {
                    quads.add(support(q) == 0 ? q :
                            new BakedQuad(q.getVertices(), -1, q.getDirection(), q.getSprite(), q.isShade(), q.hasAmbientOcclusion()));
                }
            }
            lists.add(List.copyOf(quads));
        }
        return List.copyOf(lists);
    }

    // Size the book bank and hardware separately, preserving the original UVs.
    // The books now use 13.5 of the 16 texels. The two grips keep their recess.
    static BakedModel mountPull(BakedModel source, Renderer renderer, Direction front) {
        return inDoor(source, renderer, front, (float) DoorSwing.DEPTH);
    }

    private static BakedModel inDoor(BakedModel source, Renderer renderer, Direction front, float scale) {
        var material = material(source, renderer);
        return new FurnitureModel() {
            { wrapped = source; }

            @Override
            public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
                var quads = source.getQuads(state, side, random);
                if (quads.isEmpty()) return List.of();
                var out = renderer.meshBuilder().getEmitter();
                var result = new ArrayList<BakedQuad>(quads.size());
                int dx = front.getStepX(), dz = front.getStepZ();
                for (var q : quads) {
                    out.fromVanilla(q, material, side);
                    for (int i = 0; i < 4; i++) {
                        float depth = .5f - dx * (out.x(i) - .5f) - dz * (out.z(i) - .5f);
                        float shift = depth * (1 - scale);
                        out.pos(i, out.x(i) + dx * shift, out.y(i), out.z(i) + dz * shift);
                    }
                    result.add(out.toBakedQuad(q.getSprite()));
                }
                return result;
            }
        };
    }

    record Bank(Books[] books, Books[] left, Books[] right) {
        Bank inDoor(Renderer renderer, Direction front) {
            return new Bank(mount(books, renderer, front), mount(left, renderer, front), mount(right, renderer, front));
        }

        private static Books[] mount(Books[] rows, Renderer renderer, Direction front) {
            var result = new Books[rows.length];
            for (int i = 0; i < rows.length; i++) {
                result[i] = Books.bake(BookshelfModel.inDoor(rows[i].model, renderer, front, .5f), renderer);
            }
            return result;
        }

        void emit(QuadEmitter out, int layout, int phase, Direction face,
                  Synapheia.BookPair leftEdge, Synapheia.BookPair rightEdge, boolean lower) {
            books[layout].upper.outputTo(out);
            books[Synapheia.lowerRow(layout, phase)].bottom(lower).outputTo(out);
            if (leftEdge != null) left[leftEdge.outward(face)].emit(out, lower);
            if (rightEdge != null) right[rightEdge.outward(face)].emit(out, lower);
        }
    }

    record Books(BakedModel model, Mesh upper, Mesh base, Mesh lowered) {
        Mesh bottom(boolean lower) {
            return lower ? lowered : base;
        }

        void emit(QuadEmitter out, boolean lower) {
            upper.outputTo(out);
            bottom(lower).outputTo(out);
        }

        static Books bake(BakedModel model, Renderer renderer) {
            if (renderer == null) {
                return new Books(model, null, null, null);
            }
            MeshBuilder builder = renderer.meshBuilder();
            List<Face> surfaces = faces(model);
            RenderMaterial material = material(model, renderer);
            return new Books(model, bakeRow(surfaces, builder, material, true, 0),
                    bakeRow(surfaces, builder, material, false, 0),
                    bakeRow(surfaces, builder, material, false, STEP));
        }

        private static Mesh bakeRow(List<Face> surfaces, MeshBuilder builder, RenderMaterial material,
                                    boolean upper, float drop) {
            QuadEmitter out = builder.getEmitter();
            for (Face surface : surfaces) {
                out.fromVanilla(surface.quad, material, surface.cullFace);
                if ((out.y(0) > .5f) != upper) continue;
                // Retain every authored width, spine UV and gap. Only the lower row changes height.
                if (drop != 0) {
                    for (int i = 0; i < 4; i++) {
                        out.pos(i, out.x(i), out.y(i) - drop, out.z(i));
                    }
                }
                out.emit();
            }
            return builder.build();
        }
    }

    private static RenderMaterial material(BakedModel model, Renderer renderer) {
        return renderer.materialFinder()
                .ambientOcclusion(model.useAmbientOcclusion() ? TriState.DEFAULT : TriState.FALSE).find();
    }

    private record Face(BakedQuad quad, Direction cullFace) {}

    private static List<Face> faces(BakedModel model) {
        List<Face> faces = new ArrayList<>();
        RandomSource random = RandomSource.create(0);
        for (int i = 0; i <= ModelHelper.NULL_FACE_ID; i++) {
            Direction cull = ModelHelper.faceFromIndex(i);
            for (BakedQuad quad : model.getQuads(null, cull, random)) {
                faces.add(new Face(quad, cull));
            }
        }
        return faces;
    }

    private static int support(BakedQuad quad) {
        int index = quad.getTintIndex();
        return index == LEFT || index == RIGHT || index == ABOVE || index == BELOW ? index : 0;
    }

    record Panel(int end, Mesh[][] heights) {}

    record Panels(Direction face, Panel[] parts) {
        void emit(QuadEmitter out, int tile, int joins) {
            for (Panel part : parts) {
                if ((joins & part.end) == 0) part.heights[joins >> 2][tile].outputTo(out);
            }
        }
    }

    static void emitPanels(Panels[] groups, QuadEmitter out, BlockPos pos, int joins) {
        for (Panels panels : groups) {
            if (panels.parts.length == 0) continue;
            int tile = pos == null ? 0 : Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), panels.face);
            panels.emit(out, tile, joins);
        }
    }

    static Mesh bakePull(BakedModel handle, Renderer renderer) {
        if (handle == null || renderer == null) return null;
        MeshBuilder builder = renderer.meshBuilder();
        RenderMaterial material = material(handle, renderer);
        QuadEmitter out = builder.getEmitter();
        for (Face face : faces(handle)) out.fromVanilla(face.quad, material, null).emit();
        return builder.build();
    }

    private static int edge(float y) {
        if (Math.abs(y - 3 / 64f) < .00001f) return BELOW;
        if (Math.abs(y - 61 / 64f) < .00001f) return ABOVE;
        return 0;
    }

    // Split only where the set of neighbours affecting a surface changes. A fixed
    // panel has one mesh per tile, even though it appears in all 16 join patterns.
    static Panels[] bakeCabinet(BakedModel frame, Renderer renderer, TextureAtlasSprite[] tiles, boolean opening) {
        return bakeCabinet(frame, renderer, tiles, opening, null);
    }

    static Panels[] bakeCabinet(BakedModel frame, Renderer renderer, TextureAtlasSprite[] tiles, boolean opening, DoorSwing leaf) {
        record Group(int end, int edges) {}
        Panels[] panels = new Panels[FACES.length];
        RenderMaterial material = material(frame, renderer);
        MeshBuilder builder = renderer.meshBuilder();
        List<Face> all = faces(frame);
        for (Direction face : FACES) {
            Map<Group, List<Face>> groups = new LinkedHashMap<>();
            for (Face surface : all) {
                if (surface.quad.getDirection() != face) continue;
                QuadEmitter source = builder.getEmitter().fromVanilla(surface.quad, material, surface.cullFace);
                int edges = 0;
                if (!opening || support(surface.quad) <= RIGHT) {
                    for (int i = 0; i < 4; i++) edges |= edge(source.y(i));
                }
                Group key = new Group(support(surface.quad), edges);
                groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(surface);
            }
            List<Panel> parts = new ArrayList<>();
            groups.forEach((group, surfaces) -> {
                Mesh[][] heights = new Mesh[4][];
                for (int i = 0; i < heights.length; i++) {
                    int active = i & (group.edges >> 2);
                    heights[i] = active == i ? bakePanel(surfaces, i << 2, tiles, material, builder,
                            opening ? 3/64f : STEP, leaf)
                            : heights[active];
                }
                parts.add(new Panel(group.end, heights));
            });
            panels[face.get3DDataValue()] = new Panels(face, parts.toArray(Panel[]::new));
        }
        return panels;
    }

    // SynapheiaRepeatBakedModel.applySingleCellRepeat moved to bake time. Project from
    // the rotated surface normal, independently of the original quad's optional cull face.
    private static Mesh[] bakePanel(List<Face> surfaces, int edges, TextureAtlasSprite[] tiles,
                                    RenderMaterial material, MeshBuilder builder, float step, DoorSwing leaf) {
        Mesh[] meshes = new Mesh[tiles.length];
        for (int tile = 0; tile < tiles.length; tile++) {
            QuadEmitter out = builder.getEmitter();
            for (Face surface : surfaces) {
                Direction face = surface.quad.getDirection();
                out.fromVanilla(surface.quad, material, surface.cullFace).colorIndex(-1);
                for (int i = 0; i < 4; i++) {
                    int move = edge(out.y(i)) & edges;
                    if (move != 0) {
                        out.pos(i, out.x(i), out.y(i) + (move == ABOVE ? step : -step), out.z(i));
                    }
                    if (leaf != null) {
                        // Project the flat board at its physical dimensions, before
                        // the hinge rotates it beyond the owning texture cell.
                        float x = out.x(i) > .5f ? out.x(i) - 1 + (float) leaf.width : out.x(i);
                        out.pos(i, x, out.y(i), out.z(i));
                    }
                    out.uv(i, Synapheia.u(face, out.x(i), out.z(i)), Synapheia.v(face, out.y(i), out.z(i)));
                }
                out.spriteBake(tiles[tile], MutableQuadView.BAKE_NORMALIZED).emit();
            }
            meshes[tile] = builder.build();
        }
        return meshes;
    }
}

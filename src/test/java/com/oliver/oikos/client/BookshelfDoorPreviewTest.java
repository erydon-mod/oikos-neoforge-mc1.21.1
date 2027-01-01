package com.oliver.oikos.client;

import com.oliver.oikos.BookshelfBlock;
import com.oliver.oikos.BookshelfDoorBlock;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.DoubleSummaryStatistics;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.oliver.oikos.client.BookshelfPreviewTest.*;
import static org.junit.jupiter.api.Assertions.*;

class BookshelfDoorPreviewTest {
    private record Models(BookshelfModel shelf, BookshelfModel closed, OpenDoorModel open) {}
    private Binding binding;

    @ParameterizedTest
    @EnumSource(Binding.class)
    void mixedFacingDoorsSwingOneLeftLeafOrTwoWideLeavesWithDoubleSidedPulls(Binding binding) {
        this.binding = binding;
        withAtlas(sprites -> {
            var banks = banks(binding, sprites);
            for (var wood : List.of("walnut", "oak", "ebony")) {
                for (var front : List.of(Direction.NORTH, Direction.EAST)) {
                    checkPanel(wood, front, banks, sprites);
                }
            }
        });
    }

    private void checkPanel(String wood, Direction front,
                            Map<Direction, BookshelfModel.Bank> banks, TextureAtlasSprite[] sprites) {
        var shelf = binding.shelf(wood);
        var door = binding.door(wood);
        var id = binding.id(wood);
        var renderer = IndigoRenderer.INSTANCE;
        var tiles = Arrays.copyOf(sprites, BOOKS);
        var models = new EnumMap<Direction, Models>(Direction.class);
        var leaves = new DoorLeaves(bake(id + "_door", Direction.NORTH, tiles[0]),
                renderer, tiles, banks.get(Direction.NORTH).inDoor(renderer, Direction.NORTH),
                bake("door_pull", Direction.NORTH, sprites[BRASS]));
        var handle = bake("door_pull", front, sprites[BRASS]);
        int handleFaces = handle.getQuads(null, null, RandomSource.create(0)).size();
        assertTrue(handleFaces > 0);
        for (Direction facing : List.of(front, front.getOpposite())) {
            var frame = bake(id, facing, tiles[0]);
            var open = bake(id + "_door_open", facing, tiles[0]);
            var a = banks.get(facing);
            var b = banks.get(facing.getOpposite());
            var closed = bake(id + "_door", facing, tiles[0]);
            models.put(facing, new Models(new BookshelfModel(frame, facing, renderer, tiles, a, b),
                    new BookshelfModel(closed, facing, renderer, tiles,
                            a.inDoor(renderer, facing), null,
                            BookshelfModel.mountPull(handle, renderer, facing)),
                    new OpenDoorModel(open, renderer, tiles, leaves)));
            checkOtherBinding(wood, facing, models.get(facing));
        }
        for (int width : List.of(1, 2, 4)) {
            for (int parity : List.of(0, 1, 2, 3)) {
                exercise(shelf, door, front, models, width, parity, handleFaces);
            }
        }
    }

    private record Vertex(Direction cull, float x, float y, float z, float u, float v) {}

    private static List<Vertex> vertices(Mesh mesh) {
        var result = new ArrayList<Vertex>();
        mesh.forEach(q -> {
            for (int i = 0; i < 4; i++) {
                result.add(new Vertex(q.cullFace(), q.x(i), q.y(i), q.z(i), q.u(i), q.v(i)));
            }
        });
        return result;
    }

    private static List<BlockState> cases(Binding binding, String wood, Direction facing) {
        var shelf = binding.shelf(wood).defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, facing);
        var door = binding.door(wood).defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, facing);
        return List.of(shelf, door, door.setValue(BookshelfDoorBlock.OPEN, true));
    }

    private void checkOtherBinding(String wood, Direction facing, Models models) {
        // Even in the same wood, none of the joins, rails, handles or swinging
        // leaves may change when a differently bound case replaces the air.
        var pos = new BlockPos(15, 63, -16);
        var a = pos.relative(facing.getClockWise());
        var b = pos.relative(facing.getCounterClockWise());
        for (var state : cases(binding, wood, facing)) {
            BakedModel model = BookshelfDoorBlock.isOpen(state) ? models.open
                    : state.getBlock() instanceof BookshelfDoorBlock ? models.closed : models.shelf;
            var alone = vertices(render(Map.of(pos, state), pos, model));
            assertFalse(alone.isEmpty());
            for (var other : cases(binding.other(), wood, facing.getOpposite())) {
                var wall = Map.of(pos, state, a, other, b, other, pos.above(), other, pos.below(), other);
                assertEquals(alone, vertices(render(wall, pos, model)), "joined different book bindings");
            }
        }
    }

    private void exercise(BookshelfBlock shelf, BookshelfDoorBlock door, Direction front,
                          Map<Direction, Models> models, int width, int parity, int handleFaces) {
        // Straddle chunk boundaries and reverse alternate placements. The physical opening
        // direction must agree across the entire panel, including the reversed cells.
        var origin = new BlockPos(16, 63, 16);
        Direction right = front.getCounterClockWise();
        var wall = new HashMap<BlockPos, BlockState>();
        var closedBanks = new HashMap<BlockPos, Map<Integer, Integer>>();
        for (Direction opening : new Direction[]{null, front, front.getOpposite(), null}) {
            for (int x = -1; x <= width; x++) {
                for (int y = -1; y <= 3; y++) {
                    Direction facing = ((x + y + parity) & 1) == 0 ? front : front.getOpposite();
                    boolean inside = x >= 0 && x < width && y >= 0 && y < 3;
                    if (inside && parity >= 2) facing = parity == 2 ? front : front.getOpposite();
                    var state = inside ? door.defaultBlockState().setValue(BookshelfDoorBlock.OPEN, opening != null)
                            .setValue(BookshelfDoorBlock.SWING_BACK, opening != null && facing != opening)
                            : shelf.defaultBlockState();
                    wall.put(origin.relative(right, x).above(y), state.setValue(HorizontalDirectionalBlock.FACING, facing));
                }
            }
            for (int x = -1; x <= width; x++) {
                for (int y = -1; y <= 3; y++) {
                    var pos = origin.relative(right, x).above(y);
                    var state = wall.get(pos);
                    var facing = state.getValue(HorizontalDirectionalBlock.FACING);
                    var model = models.get(facing);
                    if (state.is(door)) {
                        if (opening != null) assertEquals(opening, BookshelfDoorBlock.openingSide(state));
                        var mesh = render(wall, pos, opening != null ? models.get(opening).open : model.closed);
                        checkDoor(mesh, pos, front, x, y, width, facing, opening, handleFaces, parity >= 2);
                        if (width == 1) {
                            var books = singleLeafBooks(mesh, pos);
                            if (opening == null) closedBanks.put(pos, books);
                            else assertEquals(closedBanks.get(pos), books, "single leaf must keep its original front bank");
                        }
                    } else if (y >= 0 && y < 3) {
                        checkBesideDoor(render(wall, pos, model.shelf), front, x == -1);
                    } else if (x >= 0 && x < width) {
                        checkAboveOrBelow(render(wall, pos, model.shelf), front, y == 3);
                    }
                }
            }
        }
    }

    // The selected fore-edge must stay on the same physical side, even
    // when the player opens the door from the passage.
    private Map<Integer, Integer> singleLeafBooks(Mesh mesh, BlockPos pos) {
        var books = new HashMap<Integer, Integer>();
        int layout = Synapheia.books(pos.getX(), pos.getY(), pos.getZ()).front();
        int phase = Synapheia.rowPhase(pos.getX(), pos.getY(), pos.getZ());
        mesh.forEach(q -> {
            int slot = binding.slot(q);
            if (slot < BOOKS || slot == BRASS) return;
            assertTrue(slot < JOINTS, "unexpected seam book on a single door");
            int row = q.y(0) < .5f ? Synapheia.lowerRow(layout, phase) : layout;
            assertEquals(row, (slot - BOOKS) / TEXTURES);
            books.merge(slot, 1, Integer::sum);
        });
        assertFalse(books.isEmpty());
        return books;
    }

    static Mesh render(Map<BlockPos, BlockState> wall, BlockPos pos, BakedModel model) {
        var loader = BookshelfDoorPreviewTest.class.getClassLoader();
        var world = (BlockAndTintGetter) Proxy.newProxyInstance(loader,
                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> {
                    assertEquals("getBlockState", method.getName());
                    return wall.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
                });
        var sink = IndigoRenderer.INSTANCE.meshBuilder();
        var context = (RenderContext) Proxy.newProxyInstance(loader,
                new Class<?>[]{RenderContext.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getEmitter" -> sink.getEmitter();
                    case "hasTransform", "isFaceCulled" -> false;
                    default -> throw new AssertionError(method);
                });
        assertFalse(((net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel) model).isVanillaAdapter());
        ((net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel) model).emitBlockQuads(world, wall.get(pos), pos, null, context);
        return sink.build();
    }

    private void checkDoor(Mesh mesh, BlockPos pos, Direction front, int x, int y, int width,
                           Direction facing, Direction opening, int handleFaces, boolean aligned) {
        boolean open = opening != null;
        Leaf left = new Leaf(width), right = new Leaf(width);
        int[] counts = new int[6]; // frame, bank, seam, near pull, far pull, backing
        BitSet[] frame = { new BitSet(), new BitSet() };
        int[] hingeCaps = {0};
        mesh.forEach(q -> {
            if (open && x > 0 && x < width - 1 && y == 1) fail("interior door piece");
            int slot = binding.slot(q);
            // The complete hinge cap is exactly on the wall plane at 90°.
            // Its inward normal keeps it distinct from the outward rail.
            if (open && width == 1 && q.lightFace() == opening.getOpposite()
                    && depth(front, q, 0) == (opening == front ? 0 : 64)) {
                assertNull(q.cullFace());
                assertTrue(slot < BOOKS);
                var span = new DoubleSummaryStatistics();
                var height = new DoubleSummaryStatistics();
                for (int i = 0; i < 4; i++) {
                    assertEquals(opening == front ? 0 : 64, depth(front, q, i));
                    float u = across(front, q, i);
                    span.accept(opening == front ? u : 64 - u);
                    height.accept(q.y(i));
                    assertEquals(1 - q.y(i), q.v(i), .00001);
                }
                assertEquals(-13, span.getMin(), .00001, "The case projects over the adjacent wall");
                assertEquals(3, span.getMax(), .00001, "Meet the inner jamb edge");
                assertEquals(0, height.getMin());
                assertEquals(1, height.getMax());
                hingeCaps[0]++;
                return;
            }
            if (outside(q, front)) {
                assertTrue(open, "closed door extends outside its block");
                boolean atLeft = width == 1 ? across(front, q, 0) < 32 : x == 0;
                assertEquals(atLeft ? 0 : width - 1, x, "leaf attached in middle of panel");
                (atLeft ? left : right).accept(q, slot, front, opening, atLeft);
                return;
            }
            float offset = (open ? opening : facing) == front ? 0 : 48;
            for (int i = 0; i < 4; i++) {
                float d = depth(front, q, i) - offset;
                if (!open && slot >= BOOKS && slot != BRASS) {
                    float inside = facing == front ? d : 16-d;
                    assertTrue(inside >= .999 && inside <= 13.501, "binding cuts into the polished back");
                }
                assertTrue(d >= -.001 && d <= 16.001, "frame, books or hardware extend into the passage");
            }
            if (slot == BRASS) {
                assertFalse(open, "pull left behind on open frame");
                boolean near = depth(front, q, 0) < (front == facing ? 8 : 56);
                counts[near ? 3 : 4]++;
                for (int i = 0; i < 4; i++) {
                    float across = Synapheia.u(front, q.x(i), q.z(i)) * 64;
                    float d = (depth(front, q, i) - offset) * 4;
                    assertTrue(across >= 58.499 && across <= 61.001);
                    assertTrue(q.y(i) * 64 >= 48.999 && q.y(i) * 64 <= 59.501);
                    assertTrue(near ? d >= .249 && d <= 1.751 : d >= 62.249 && d <= 63.751);
                }
            } else if (slot < BOOKS) {
                counts[0]++;
                if (!open && q.lightFace() == facing.getOpposite()
                        && Math.abs(depth(front,q,0) - (facing == front ? 15.5 : 48.5)) < .001) {
                    counts[5]++;
                    assertNull(q.cullFace(), "a wall beyond the passage must not hide the back");
                }
                assertEquals(Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), q.lightFace()), slot);
                if (open) {
                    // Every vertex of a quad must lie within the same outer strip.
                    int strip = 15;
                    for (int i = 0; i < 4; i++) {
                        float u = (x + Synapheia.u(front, q.x(i), q.z(i))) * 64;
                        float v = (y + q.y(i)) * 64;
                        if (u > 3.001) strip &= ~1;
                        if (u < 64 * width - 3.001) strip &= ~2;
                        if (v > 3.001) strip &= ~4;
                        if (v < 188.999) strip &= ~8;
                    }
                    assertNotEquals(0, strip, "internal frame across the open doorway");
                    if (q.lightFace().getAxis() == front.getAxis()) {
                        var face = frame[q.lightFace() == front ? 0 : 1];
                        int u0 = Math.round(64 * Synapheia.u(front, q.x(0), q.z(0)));
                        int u2 = Math.round(64 * Synapheia.u(front, q.x(2), q.z(2)));
                        int v0 = Math.round(64 * q.y(0)), v2 = Math.round(64 * q.y(2));
                        for (int row = Math.min(v0, v2); row < Math.max(v0, v2); row++) {
                            face.set(row * 64 + Math.min(u0, u2), row * 64 + Math.max(u0, u2));
                        }
                    }
                }
            } else {
                assertFalse(open, "books remain in open doorway");
                assertTrue(slot < EDGE_LEFT, "door jamb replaced with a slim edge book");
                if (slot >= JOINTS) {
                    for (int i = 0; i < 4; i++) {
                        float across = Synapheia.u(front, q.x(i), q.z(i)) * 64;
                        assertTrue((x > 0 && across <= 3.001) || (x < width - 1 && across >= 60.999),
                                "wrong seam end");
                    }
                }
                counts[slot < JOINTS ? 1 : 2]++;
            }
        });
        assertEquals(open && width == 1 ? 1 : 0, hingeCaps[0]);
        int pullPerFace = y == 0 ? handleFaces / 2 : 0;
        int fixed = !open && x == width - 1 ? pullPerFace : 0;
        assertEquals(fixed, counts[3]);
        assertEquals(fixed, counts[4]);
        if (open) {
            // The outer strip test above excludes stray quads. Count unique texels on
            // both faces to detect holes where a missing rail meets a continuous jamb.
            // The viewer's left is the canonical right when opening from behind.
            left.verify(width == 1 ? opening == front : x == 0, pullPerFace);
            right.verify(width == 1 ? opening != front : x == width - 1, pullPerFace);
            int jamb = (x == 0 ? 3 : 0) + (x == width - 1 ? 3 : 0);
            int area = jamb * 64 + (y == 1 ? 0 : 3 * (64 - jamb));
            assertEquals(area, frame[0].cardinality());
            assertEquals(area, frame[1].cardinality());
        } else {
            int seams = aligned ? (x > 0 ? 1 : 0) + (x < width - 1 ? 1 : 0) : 0;
            assertEquals(28 - 7 * seams, counts[0]);
            assertTrue(counts[1] > 0);
            assertEquals(6 * seams, counts[2]);
            assertEquals(1, counts[5], "continuous rear board");
        }
    }

    private static boolean outside(QuadView q, Direction front) {
        for (int i = 0; i < 4; i++) {
            float d = depth(front, q, i);
            if (d < -.001 || d > 64.001) return true;
        }
        return false;
    }

    private static float across(Direction front, QuadView q, int i) {
        // Unlike a wood UV, this coordinate can be negative or exceed one block.
        return (1 - (front == Direction.NORTH ? q.x(i) : q.z(i))) * 64;
    }

    /** Undo the rotation in texels. Measure the mesh itself, independently of the swing helper. */
    private static final class Leaf {
        private final double cos, sin;
        private final int width;
        private final Pull inner = new Pull(), outer = new Pull();
        private double minSpan = 64, maxSpan, minDepth = 64, maxDepth;
        private int rows, wood;

        Leaf(int columns) {
            width = columns == 1 ? 58 : 61;
            double angle = Math.toRadians(columns == 1 ? 90 : 60);
            cos = Math.cos(angle);
            sin = Math.sin(angle);
        }

        void accept(QuadView q, int slot, Direction front, Direction opening, boolean left) {
            assertNull(q.cullFace(), "a neighbour beside the hinge could hide this leaf");
            assertTrue(slot >= 0 && slot <= BRASS);
            if (slot < BOOKS) wood++;
            else if (slot != BRASS) rows |= q.y(0) < .5f ? 1 : 2;
            Pull pull = null;
            float minU = 1, maxU = 0, minV = 1, maxV = 0;
            for (int i = 0; i < 4; i++) {
                double u = across(front, q, i);
                double inward = (left ? u : 64 - u) - 3;
                double d = depth(front, q, i);
                double out = opening == front ? -d : d - 64;
                assertTrue(out >= -.001, "swung away from the player");
                assertTrue(q.y(i) >= -.0001 && q.y(i) <= 1.0001);
                double span = inward * cos + out * sin;
                double thickness = out * cos - inward * sin;
                if (slot == BRASS) {
                    if (i == 0) pull = thickness < 8 ? inner : outer;
                    pull.edge.accept(width - span);
                    pull.height.accept(q.y(i) * 64);
                    pull.inset.accept(pull == inner ? thickness : 16 - thickness);
                }
                minSpan = Math.min(minSpan, span);
                maxSpan = Math.max(maxSpan, span);
                minDepth = Math.min(minDepth, thickness);
                maxDepth = Math.max(maxDepth, thickness);
                // Vertices beyond the original cell still use a single, non-collapsed atlas sprite.
                float localU = q.u(i) * SLOTS - slot, localV = q.v(i);
                minU = Math.min(minU, localU);
                maxU = Math.max(maxU, localU);
                minV = Math.min(minV, localV);
                maxV = Math.max(maxV, localV);
            }
            assertTrue(minU >= -.0001 && maxU <= 1.0001 && minU < maxU, "invalid leaf U range");
            assertTrue(minV >= -.0001 && maxV <= 1.0001 && minV < maxV, "invalid leaf V range");
        }

        void verify(boolean expected, int pullPerFace) {
            assertEquals(expected ? 3 : 0, rows, "book rows on swung leaf");
            assertEquals(expected, wood > 0, "wooden casing on swung leaf");
            inner.verify(expected ? pullPerFace : 0);
            outer.verify(expected ? pullPerFace : 0);
            if (expected) {
                assertEquals(0, minSpan, .002);
                assertEquals(width, maxSpan, .002);
                assertEquals(0, minDepth, .002);
                assertEquals(16, maxDepth, .002, "leaf must be a quarter block deep");
            }
        }
    }

    /** Pull extents in the leaf's own coordinates, after undoing its swing. */
    private static final class Pull {
        private final DoubleSummaryStatistics edge = new DoubleSummaryStatistics();
        private final DoubleSummaryStatistics height = new DoubleSummaryStatistics();
        private final DoubleSummaryStatistics inset = new DoubleSummaryStatistics();

        void verify(int quads) {
            assertEquals(4L * quads, edge.getCount(), "one pull per face on the bottom leaf only");
            if (quads == 0) return;
            assertEquals(3, edge.getMin(), .002, "pull belongs at the free edge");
            assertEquals(5.5, edge.getMax(), .002);
            assertEquals(49, height.getMin(), .002);
            assertEquals(59.5, height.getMax(), .002);
            assertEquals(.0625, inset.getMin(), .002);
            assertEquals(.4375, inset.getMax(), .002);
        }
    }

    private void checkBesideDoor(Mesh mesh, Direction front, boolean onLeft) {
        int[] edges = new int[4];
        Direction join = onLeft ? front.getCounterClockWise() : front.getClockWise();
        mesh.forEach(q -> {
            int slot = binding.slot(q);
            // The narrow leaf projects 13 texels into this neighbouring
            // cell. No shelf face at either wall plane can face inward too.
            if (q.lightFace().getAxis() == front.getAxis()) {
                float plane = q.lightFace() == front ? 64 : 0;
                assertFalse(depth(front, q, 0) == plane && depth(front, q, 1) == plane
                        && depth(front, q, 2) == plane && depth(front, q, 3) == plane,
                        "An inward shelf face competes with the open case");
            }
            if (join == q.cullFace()) {
                assertTrue(slot < BOOKS, "only the outer wood face may remain against the jamb");
                edges[2]++;
            }
            if (slot < BOOKS && q.lightFace() == join.getOpposite()) {
                int corners = 0;
                for (int i = 0; i < 4; i++) {
                    if (Math.abs(Synapheia.u(front, q.x(i), q.z(i)) - (onLeft ? 1 : 0)) > 1e-5) continue;
                    assertNull(q.cullFace(), "jamb must never hide the inner lining");
                    float depth = Synapheia.v(Direction.UP, q.y(i),
                            front.getAxis() == Direction.Axis.Z ? q.z(i) : q.x(i));
                    assertEquals(Math.round(depth), depth, .00001f);
                    assertEquals(Math.round(q.y(i)), q.y(i), .00001f);
                    corners |= 1 << (Math.round(depth) + 2 * Math.round(q.y(i)));
                }
                if (corners == 15) edges[3]++;
            }
            if (slot < JOINTS) return;
            assertTrue(slot >= EDGE_LEFT && slot < EDGE_RIGHT + TEXTURES, "ordinary shelf needs a complete slim binding");
            edges[(slot - EDGE_LEFT) / TEXTURES]++;
            for (int i = 0; i < 4; i++) {
                float u = Synapheia.u(front, q.x(i), q.z(i)) * 64;
                assertTrue(onLeft ? u >= 60.999 : u <= 3.001);
            }
        });
        assertArrayEquals(new int[]{6, 6, 1, 1}, edges);
    }

    private void checkAboveOrBelow(Mesh mesh, Direction front, boolean above) {
        int[] rim = new int[1];
        mesh.forEach(q -> {
            int slot = binding.slot(q);
            assertNotEquals(BRASS, slot);
            if (slot >= BOOKS || q.cullFace() != front) return;
            for (int i = 0; i < 4; i++) {
                int y = Math.round(q.y(i) * 64);
                assertNotEquals(above ? 3 : 61, y);
                if (y == (above ? 1 : 63)) rim[0]++;
            }
        });
        assertTrue(rim[0] > 0, "ordinary shelf failed to join vertically to the door");
    }

    private static float depth(Direction front, QuadView q, int i) {
        return (front == Direction.NORTH ? q.z(i) : 1 - q.x(i)) * 64;
    }
}

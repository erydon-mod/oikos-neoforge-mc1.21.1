package com.oliver.oikos.client;

import net.minecraft.resources.ResourceLocation;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.WindowBlock;
import com.oliver.oikos.WindowGothicBlock;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.BlockAndTintGetter;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;

import static com.oliver.oikos.WindowBlock.*;
import static com.oliver.oikos.client.BookshelfDoorPreviewTest.render;
import static com.oliver.oikos.client.BookshelfPreviewTest.*;
import static org.junit.jupiter.api.Assertions.*;

class WindowModelTest {
    private static final BlockPos POS = new BlockPos(-16, 63, 15);
    private static final int PANE = 900, LEAD = 901, SILVER = 902, BRONZE = 903;

    private static int slot(String path) {
        return switch (path) {
            case "block/wine/glass" -> PANE;
            case "block/window/lead" -> LEAD;
            case "block/bedroom/silver" -> SILVER;
            case "block/lights/bronze" -> BRONZE;
            default -> {
                String[] tokens = path.split("/");
                yield timberOffset(tokens[1]) + Integer.parseInt(tokens[2]);
            }
        };
    }

    private static void checkGrain(QuadView quad, String wood) {
        // Project the actual rotated and clipped piece into its world cell.
        // An overhanging sill can lie in the next tile, across a chunk boundary.
        Direction face = quad.lightFace();
        int dx = (int) Math.floor((quad.x(0) + quad.x(1) + quad.x(2) + quad.x(3)) / 4);
        int dy = (int) Math.floor((quad.y(0) + quad.y(1) + quad.y(2) + quad.y(3)) / 4);
        int dz = (int) Math.floor((quad.z(0) + quad.z(1) + quad.z(2) + quad.z(3)) / 4);
        int tile = Synapheia.repeatTileIndex(POS.getX() + dx, POS.getY() + dy, POS.getZ() + dz, face);
        for (int i = 0; i < 4; i++) {
            float x = quad.x(i) - dx, y = quad.y(i) - dy, z = quad.z(i) - dz;
            if (face.getAxis() != Direction.Axis.X) assertTrue(x >= 0 && x <= 1);
            if (face.getAxis() != Direction.Axis.Y) assertTrue(y >= 0 && y <= 1);
            if (face.getAxis() != Direction.Axis.Z) assertTrue(z >= 0 && z <= 1);
            assertEquals(timberOffset(wood) + tile + Synapheia.u(face, x, z), quad.u(i) * SLOTS, .003);
            assertEquals(Synapheia.v(face, y, z), quad.v(i), .003);
        }
    }

    private static void check(WindowModel model, Map<BlockPos, BlockState> wall, TextureAtlasSprite[] atlas) {
        var state = wall.get(POS);
        var view = (BlockAndTintGetter) Proxy.newProxyInstance(WindowModelTest.class.getClassLoader(),
                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> {
                    assertEquals("getBlockState", method.getName());
                    return wall.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
                });
        var solid = new ArrayList<BakedQuad>();
        var panes = new ArrayList<BakedQuad>();
        new SodiumTerrain(view, POS, new SodiumTerrain.Scratch()).render(() -> {
            var quads = model.getQuads(state, null, null);
            (SodiumTerrain.glassPass() ? panes : solid).addAll(quads);
        });
        assertTrue(solid.stream().noneMatch(q -> q.getSprite() == atlas[PANE]));
        assertTrue(panes.stream().allMatch(q -> q.getSprite() == atlas[PANE]));
        var counts = new int[2];
        render(wall, POS, model).forEach(q -> {
            // Indigo truncates each component to a signed byte. Check the
            // actual winding as well as the maximum combined packing error.
            var n = q.faceNormal();
            assertEquals(1, n.length(), Math.sqrt(3) / 127, state::toString);
            float ax = q.x(2) - q.x(0), ay = q.y(2) - q.y(0), az = q.z(2) - q.z(0);
            float bx = q.x(3) - q.x(1), by = q.y(3) - q.y(1), bz = q.z(3) - q.z(1);
            float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
            double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
            assertEquals(nx / length, n.x(), 1d / 127, state::toString);
            assertEquals(ny / length, n.y(), 1d / 127, state::toString);
            assertEquals(nz / length, n.z(), 1d / 127, state::toString);
            boolean glass = q.material().blendMode() == BlendMode.TRANSLUCENT;
            counts[glass ? 1 : 0]++;
            assertNull(q.cullFace(), "A neighbour could hide the window reveal");
            if (!glass && q.u(0) * SLOTS < PANE) checkGrain(q, ((WindowBlock) state.getBlock()).wood);
            for (int i = 0; i < 4; i++) {
                assertTrue(Float.isFinite(q.u(i)) && Float.isFinite(q.v(i)));
                if (glass) assertEquals(PANE + .5, q.u(i) * SLOTS, .501);
            }
        });
        assertEquals(solid.size(), counts[0]);
        assertEquals(panes.size(), counts[1]);
        String style = ((WindowBlock) state.getBlock()).style;
        long silver = solid.stream().filter(q -> q.getSprite() == atlas[SILVER]).count();
        if (!state.getValue(GLASS).isTwoWay()) assertEquals(0L, silver);
        else if (style.equals("georgian") || style.equals("gothic")) assertEquals(panes.size(), silver);
        else {
            // Tracery and lead are fitted into the outside face only. Its
            // many individual panes share a single sheet on the inside.
            assertEquals(!panes.isEmpty(), silver > 0);
            var clear = new HashMap<>(wall);
            clear.put(POS, state.setValue(GLASS, Glass.NORMAL));
            var count = new int[1];
            render(clear, POS, model).forEach(q -> {
                if (q.material().blendMode() == BlendMode.TRANSLUCENT) count[0]++;
            });
            assertEquals(count[0], silver + panes.size());
        }
        if (!state.getValue(OPEN) || !wall.containsKey(POS.above())) {
            assertFalse(panes.isEmpty());
            assertEquals(!style.equals("modern") && !style.equals("byzantine"),
                    solid.stream().anyMatch(q -> q.getSprite() == atlas[LEAD]));
            Direction outside = state.getValue(FACING);
            if (state.getValue(SILL_SIDE) == SillSide.INWARD) outside = outside.getOpposite();
            if (state.getValue(GLASS) == Glass.TWO_WAY_REVERSED) outside = outside.getOpposite();
            if (state.getValue(GLASS).isTwoWay())
                for (var q : solid) if (q.getSprite() == atlas[SILVER] && q.getDirection().getAxis() == outside.getAxis())
                    assertEquals(outside, q.getDirection());
        }
    }

    @Test void allFinishesCornersAndCasementsSeparateGlassOnBothRenderers() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(null);
            Oikos.WINDOWS.forEach((path, block) -> {
                var fallback = bake(path, Direction.NORTH, atlas[timberOffset(block.wood)]);
                var item = models.wrap(fallback, new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath("oikos", path), "inventory"), null,
                        id -> atlas[slot(id.texture().getPath())]);
                var icon = item.getQuads(null, null, null);
                assertTrue(icon.stream().anyMatch(q -> q.getSprite() == atlas[PANE]));
                assertEquals(block.style.equals("byzantine"), icon.stream().anyMatch(q -> q.getSprite() == atlas[BRONZE]));
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    var model = assertInstanceOf(WindowModel.class, models.wrap(fallback, BlockModelShaper.stateToModelLocation(state),
                            null, id -> atlas[slot(id.texture().getPath())]));
                    assertTrue(SodiumTerrain.furniture(model));
                    check(model, Map.of(POS, state), atlas);
                    check(model, Map.of(POS, state, POS.above(), state), atlas);
                    if (state.getValue(OPEN) && secondaryFacing(state) == null) {
                        Direction side = state.getValue(FACING).getClockWise();
                        check(model, Map.of(POS, state, POS.below(), state, POS.relative(side), state), atlas);
                        check(model, Map.of(POS, state, POS.above(), state, POS.relative(side), state,
                                POS.relative(side.getOpposite()), state), atlas);
                    }
                }
            });
        });
    }

    @Test void adjoiningCasementsKeepOneCompleteHeadPerColumnAndHideOnlyTheTouchingCaps() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(null);
            Oikos.WINDOWS.forEach((path, block) -> {
                if (block.style.equals("georgian") || block.style.equals("gothic")) return;
                var head = block.defaultBlockState().setValue(FACING, Direction.NORTH).setValue(SILL_SIDE, SillSide.NONE);
                var fallback = bake(path, Direction.NORTH, atlas[timberOffset(block.wood)]);
                var model = models.wrap(fallback, BlockModelShaper.stateToModelLocation(head), null,
                        id -> atlas[slot(id.texture().getPath())]);
                var alone = glazing(render(Map.of(POS, head), POS, model), true, true);
                var pair = Map.of(POS, head, POS.east(), head);
                assertFalse(alone.isEmpty(), path);
                assertEquals(alone, glazing(render(pair, POS, model), true, false), path);
                assertEquals(alone, glazing(render(pair, POS.east(), model), false, true), path);
            });
        });
    }

    @Test void byzantineBarsFollowTheTimberAndKeepFiveTallLightsOnEachSideOfTheSash() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(null);
            Oikos.WINDOWS.forEach((path, block) -> {
                if (!block.style.equals("byzantine")) return;
                int wood = timberOffset(block.wood);
                var fallback = bake(path, Direction.NORTH, atlas[wood]);
                var base = block.defaultBlockState().setValue(FACING, Direction.NORTH);
                var model = models.wrap(fallback, BlockModelShaper.stateToModelLocation(base), null,
                        id -> atlas[slot(id.texture().getPath())]);
                for (var sill : SillSide.values()) {
                    var state = base.setValue(SILL_SIDE, sill);
                    var lowest = new float[]{16};
                    render(Map.of(POS, state), POS, model).forEach(q -> {
                        if (q.material().blendMode() == BlendMode.TRANSLUCENT)
                            for (int i = 0; i < 4; i++) lowest[0] = Math.min(lowest[0], 16 * q.y(i));
                    });
                    assertEquals(sill == SillSide.NONE ? .64 : 1.64, lowest[0], .001, path);
                }
                for (var face : new Direction[]{Direction.NORTH, Direction.EAST, Direction.WEST}) {
                    var hinge = face == Direction.EAST ? WindowGothicBlock.Join.HINGE_RIGHT : WindowGothicBlock.Join.HINGE_LEFT;
                    var state = base.setValue(OPEN, face != Direction.NORTH).setValue(WindowGothicBlock.JOIN, hinge);
                    var wall = Map.of(POS, state, POS.above(), state, POS.above(2), state);
                    var left = new BitSet();
                    var right = new BitSet();
                    var timber = new BitSet();
                    // Project each row back into its closed plane. One pane
                    // crosses a block boundary, so count continuous runs of glass.
                    for (var at : wall.keySet()) {
                        int row = at.getY() - POS.getY();
                        Direction front = row == 2 ? Direction.NORTH : face;
                        render(wall, at, model).forEach(q -> {
                            if (q.lightFace() != front) return;
                            float x0 = 16, x1 = 0, y0 = 1, y1 = 0;
                            for (int i = 0; i < 4; i++) {
                                float x = front == Direction.NORTH ? q.x(i) * 16 : 1.65f + q.z(i) * 16;
                                x0 = Math.min(x0, x);
                                x1 = Math.max(x1, x);
                                y0 = Math.min(y0, q.y(i));
                                y1 = Math.max(y1, q.y(i));
                            }
                            if (row == 2 && y0 >= .5f) return; // fan
                            int lo = Math.round((row + y0) * 256), hi = Math.round((row + y1) * 256);
                            if (q.material().blendMode() == BlendMode.TRANSLUCENT) {
                                assertTrue(x1 < 8 || x0 > 8, path);
                                (x1 < 8 ? left : right).set(lo, hi);
                            } else if (x0 < 8 && x1 > 8) {
                                float tile = q.u(0) * SLOTS;
                                assertTrue(tile >= wood && tile <= wood + 36, path);
                                timber.set(lo, hi);
                            }
                        });
                    }
                    assertEquals(left, right, path);
                    int lights = 0;
                    for (int i = left.nextSetBit(0); i >= 0; i = left.nextSetBit(left.nextClearBit(i))) lights++;
                    assertEquals(5, lights, path);
                    left.andNot(timber);
                    assertTrue(left.isEmpty(), "No centre bar in " + path);
                }
            });
        });
    }

    @Test void joinedByzantineLeavesHideOnlyTheContactAndKeepTheDeeperRearJamb() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(null);
            Oikos.WINDOWS.forEach((path, block) -> {
                if (!block.style.equals("byzantine")) return;
                var fallback = bake(path, Direction.NORTH, atlas[timberOffset(block.wood)]);
                for (var sill : SillSide.values()) for (boolean middle : new boolean[]{false, true}) {
                    var state = block.defaultBlockState().setValue(FACING, Direction.NORTH).setValue(SILL_SIDE, sill);
                    var model = models.wrap(fallback, BlockModelShaper.stateToModelLocation(state), null,
                            id -> atlas[slot(id.texture().getPath())]);
                    var pair = new HashMap<BlockPos, BlockState>();
                    for (var col : new BlockPos[]{POS, POS.east()}) {
                        pair.put(col, state);
                        pair.put(col.above(), state);
                        if (middle) pair.put(col.below(), state);
                    }
                    render(pair, POS, model).forEach(q -> assertFalse(onEnd(q, 1), path));
                    var rear = new ArrayList<Vec3>();
                    render(pair, POS.east(), model).forEach(q -> {
                        if (!onEnd(q, 0)) return;
                        assertEquals(Direction.WEST, q.lightFace());
                        for (int i = 0; i < 4; i++) rear.add(new Vec3(0, q.y(i) * 16, q.z(i) * 16));
                    });
                    double base = middle || sill == SillSide.NONE ? 0 : 1.5;
                    assertEquals(4, rear.size(), path);
                    for (double y : new double[]{base, 16}) for (double z : new double[]{2.75, 4})
                        assertTrue(rear.contains(new Vec3(0, y, z)), path);
                }
            });
        });
    }

    private static boolean onEnd(QuadView q, int side) {
        return q.x(0) == side && q.x(1) == side && q.x(2) == side && q.x(3) == side;
    }

    private static ArrayList<Vec3> glazing(Mesh mesh, boolean west, boolean east) {
        var points = new ArrayList<Vec3>();
        var caps = new int[2];
        mesh.forEach(q -> {
            if (q.material().blendMode() == BlendMode.TRANSLUCENT) {
                for (int i = 0; i < 4; i++) points.add(new Vec3(q.x(i), q.y(i), q.z(i)));
            }
            for (int side = 0; side <= 1; side++) {
                if (onEnd(q, side)) caps[side]++;
            }
        });
        assertEquals(west, caps[0] > 0);
        assertEquals(east, caps[1] > 0);
        return points;
    }
}

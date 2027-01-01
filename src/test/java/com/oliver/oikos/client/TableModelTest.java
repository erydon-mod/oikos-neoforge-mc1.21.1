package com.oliver.oikos.client;

import net.minecraft.resources.ResourceLocation;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.TableBlock;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.function.Function;

import static com.oliver.oikos.client.BookshelfPreviewTest.timberOffset;
import static com.oliver.oikos.client.BookshelfDoorPreviewTest.render;
import static com.oliver.oikos.client.BookshelfPreviewTest.*;
import static org.junit.jupiter.api.Assertions.*;

class TableModelTest {
    private static final BlockPos POS = new BlockPos(-13, 63, -8);

    private static BlockAndTintGetter view(Map<BlockPos, BlockState> cells) {
        return (BlockAndTintGetter) Proxy.newProxyInstance(TableModelTest.class.getClassLoader(),
                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> {
                    assertEquals("getBlockState", method.getName());
                    return cells.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
                });
    }

    private static TableModel wrap(OikosClient.Models models, TextureAtlasSprite[] atlas, TableBlock table, boolean item) {
        return wrap(models, atlas, table, item, table.defaultBlockState());
    }

    private static TableModel wrap(OikosClient.Models models, TextureAtlasSprite[] atlas, TableBlock table, boolean item,
                                   BlockState state) {
        Function<Material, TextureAtlasSprite> texture = id -> {
            String path = id.texture().getPath();
            return atlas[timberOffset(path.split("/")[1])
                    + Integer.parseInt(path.substring(path.lastIndexOf('/') + 1))];
        };
        var original = bake(table.path(), Direction.NORTH, atlas[0]);
        var id = item ? new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath("oikos", table.path()), "inventory")
                : BlockModelShaper.stateToModelLocation(state);
        return assertInstanceOf(TableModel.class, models.wrap(original, id, null, texture));
    }

    @Test
    void everyArrangementHasOneCompleteTopAndOnlyTheExposedCornerLegs() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var table : Oikos.TABLES) for (var state : table.getStateDefinition().getPossibleStates()) {
                float height = TableBlock.isLow(state) ? .5f : 1;
                var model = wrap(models, atlas, table, false, state);
                assertTrue(SodiumTerrain.furniture(model));
                int base = timberOffset(table.wood());
                var item = wrap(models, atlas, table, true);
                assertTrue(item.isVanillaAdapter());
                assertSame(item.getQuads(null, null, null), item.getQuads(null, null, null));
                for (int mask = 0; mask < 16; mask++) {
                    var cells = new HashMap<BlockPos, BlockState>();
                    cells.put(POS, state);
                    for (Direction side : Direction.Plane.HORIZONTAL) {
                        if ((mask & (1 << side.get2DDataValue())) != 0) cells.put(POS.relative(side), state);
                    }
                    for (Direction side : Direction.Plane.HORIZONTAL) {
                        cells.put(POS.relative(side).relative(side.getClockWise()), state);
                    }
                    var world = view(cells);
                    assertEquals(mask, TableBlock.connections(world, POS, state));
                    var shape = state.getCollisionShape(world, POS);
                    assertEquals(height, shape.max(Direction.Axis.Y));
                    var expected = new HashSet<Integer>();
                    for (int corner = 0; corner < 4; corner++) {
                        int x = (corner & 1) == 0 ? -1 : 1;
                        int z = (corner & 2) == 0 ? -1 : 1;
                        boolean leg = !cells.containsKey(POS.offset(x, 0, 0)) && !cells.containsKey(POS.offset(0, 0, z));
                        if (leg) expected.add(corner);
                        assertEquals(leg, shape.toAabbs().stream().anyMatch(b ->
                                b.contains(.5+x*29./64, .125, .5+z*29./64)));
                    }
                    var feet = new HashSet<Integer>();
                    var baked = new ArrayList<BakedQuad>();
                    new SodiumTerrain(world, POS).render(() -> baked.addAll(model.getQuads(state, null, null)));
                    int[] emitted = {0};
                    double[] area = {0};
                    render(cells, POS, model).forEach(q -> {
                        assertEquals(1, q.faceNormal().length(), .015);
                        int wood = q.tag() == FurnitureMeshes.INLAY ? timberOffset(Oikos.inlayWood(table.wood())) : base;
                        int slot = wood + Synapheia.repeatTileIndex(POS.getX(), POS.getY(), POS.getZ(), q.lightFace());
                        var quad = baked.get(emitted[0]++);
                        assertSame(atlas[slot], quad.getSprite());
                        for (int i = 0; i < 4; i++) {
                            float x = q.x(i), y = q.y(i), z = q.z(i);
                            assertTrue(x >= 0 && x <= 1 && y >= 0 && y <= height && z >= 0 && z <= 1);
                            int stride = quad.getVertices().length/4;
                            assertEquals(x, Float.intBitsToFloat(quad.getVertices()[i*stride]));
                            assertEquals(y, Float.intBitsToFloat(quad.getVertices()[i*stride+1]));
                            assertEquals(z, Float.intBitsToFloat(quad.getVertices()[i*stride+2]));
                            assertEquals(slot + Synapheia.u(q.lightFace(), x, z), q.u(i)*SLOTS, .003);
                            if (y == 0) feet.add((x > .5 ? 1 : 0) + (z > .5 ? 2 : 0));
                            if (height == 1 && y < 45f/64) {
                                assertTrue(Math.max(Math.min(x, 1-x), Math.min(z, 1-z)) <= 4.75f/64);
                            }
                            if (height == .5f && y < 20f/64) {
                                assertTrue(Math.max(Math.min(x, 1-x), Math.min(z, 1-z)) <= 6f/64);
                            }
                            if (q.y(0)==height && q.y(1)==height && q.y(2)==height && q.y(3)==height) {
                                assertEquals(Direction.UP, q.lightFace());
                                int j = (i + 1) % 4;
                                area[0] += (z*q.x(j) - x*q.z(j)) / 2;
                            }
                        }
                    });
                    assertEquals(baked.size(), emitted[0]);
                    assertEquals(1, area[0], 1e-6);
                    assertEquals(expected, feet);
                    if (mask == 15) assertEquals(2, emitted[0]);
                    if (mask == 0) {
                        assertEquals(item.getQuads(null, null, null).size(), emitted[0]);
                        assertTrue(emitted[0] < 1000);
                    }
                }
            }
        });
    }

    @Test
    void missingDiagonalsTurnTheStringingAndSupportBothRailsWithOnePost() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var table : Oikos.TABLES) for (var state : table.getStateDefinition().getPossibleStates()) {
                float height = TableBlock.isLow(state) ? .5f : 1;
                var model = wrap(models, atlas, table, false, state);
                var cells = new HashMap<BlockPos, BlockState>();
                cells.put(POS, state);
                var world = view(cells);
                var seen = new HashSet<Integer>();
                for (int pattern = 0; pattern < 256; pattern++) {
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        int bit = 1 << d.get2DDataValue();
                        var next = POS.relative(d);
                        var corner = next.relative(d.getClockWise());
                        if ((pattern & bit) != 0) cells.put(next, state);
                        else cells.remove(next);
                        if ((pattern & (bit << 4)) != 0) cells.put(corner, state);
                        else cells.remove(corner);
                    }
                    int mask = TableBlock.connections(world, POS, state);
                    int top = TableBlock.layout(world, state, POS, mask);
                    if (!seen.add(top)) continue;
                    double[] area = {0, 0};
                    int[] footFaces = new int[4];
                    render(cells, POS, model).forEach(q -> {
                        assertEquals(1, q.faceNormal().length(), .015);
                        if (q.y(0)==0 && q.y(1)==0 && q.y(2)==0 && q.y(3)==0) {
                            footFaces[(q.x(0) > .5 ? 1 : 0) + (q.z(0) > .5 ? 2 : 0)]++;
                        }
                        if (q.y(0)!=height || q.y(1)!=height || q.y(2)!=height || q.y(3)!=height) return;
                        assertEquals(Direction.UP, q.lightFace());
                        for (int i = 0; i < 4; i++) {
                            int j = (i + 1) % 4;
                            area[q.tag()] += (q.z(i)*q.x(j) - q.x(i)*q.z(j))/2;
                        }
                    });
                    assertEquals(1, area[0] + area[1], 1e-6);
                    assertEquals(!table.style().equals("modern") && top != 15, area[FurnitureMeshes.INLAY] > 0);
                    var boxes = state.getCollisionShape(world, POS).toAabbs();
                    for (int corner = 0; corner < 4; corner++) {
                        int x = (corner & 1) == 0 ? -1 : 1;
                        int z = (corner & 2) == 0 ? -1 : 1;
                        boolean a = cells.containsKey(POS.offset(x, 0, 0));
                        boolean b = cells.containsKey(POS.offset(0, 0, z));
                        boolean leg = (!a && !b) || (a && b && !cells.containsKey(POS.offset(x, 0, z)));
                        // Each octagonal foot is capped with three quads.
                        assertEquals(leg ? 3 : 0, footFaces[corner]);
                        assertEquals(leg, boxes.stream().anyMatch(box ->
                                box.contains(.5+x*29./64, .125, .5+z*29./64)));
                    }
                }
                assertEquals(47, seen.size());
            }
        });
    }

    @Test
    void gothicRailsMeetThroughTheMiddleOfAnInlayAndCloseAtEveryInsideBend() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var table : Oikos.TABLES) for (var state : table.getStateDefinition().getPossibleStates()) {
                if (!table.style().equals("gothic")) continue;
                var model = wrap(models, atlas, table, false, state);
                boolean low = TableBlock.isLow(state);
                var diamond = new Edge(FurnitureMeshes.INLAY, Math.round(1.87f*256),
                        Math.round((low ? 25.7375f : 55.65f) * 256));
                var drop = new Edge(FurnitureMeshes.WOOD, 3*256, Math.round((low ? 20.375f : 48.5f) * 256));
                var bevel = new Edge(FurnitureMeshes.WOOD, Math.round(1.25f*256),
                        Math.round((low ? 29.75f : 61f) * 256));
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    Direction end = side.getClockWise();
                    var other = POS.relative(end);
                    var wall = Map.of(POS, state, other, state);
                    var left = seam(wall, POS, model, side, end);
                    var right = seam(wall, other, model, side, end.getOpposite());
                    assertEquals(left, right);
                    assertTrue(left.contains(diamond));
                    assertTrue(left.contains(drop));

                    // At a concave corner the central cell must carry both
                    // apron ends all the way down to the pendant's bottom.
                    var elbow = Map.of(POS, state, POS.relative(side), state, other, state);
                    var edges = java.util.Set.of(bevel, drop);
                    assertTrue(seam(elbow, POS, model, side, end).containsAll(edges));
                    assertTrue(seam(elbow, POS, model, end, side).containsAll(edges));
                }
            }
        });
    }

    private record Edge(int kind, int inset, int height) {}

    private static HashSet<Edge> seam(Map<BlockPos, BlockState> cells, BlockPos pos, TableModel model,
                                      Direction side, Direction end) {
        var vertices = new HashSet<Edge>();
        float top = TableBlock.isLow(cells.get(pos)) ? .5f : 1;
        render(cells, pos, model).forEach(q -> {
            for (int i = 0; i < 4; i++) {
                float dx = q.x(i) - .5f, dz = q.z(i) - .5f;
                if (dx*end.getStepX() + dz*end.getStepZ() != .5f) continue;
                float inset = .5f - dx*side.getStepX() - dz*side.getStepZ();
                if (inset < .125f && q.y(i) < top) {
                    vertices.add(new Edge(q.tag(), Math.round(inset * 16384), Math.round(q.y(i) * 16384)));
                }
            }
        });
        return vertices;
    }

    private static int count(Map<BlockPos, BlockState> cells, TableModel model) {
        int[] size = {0};
        render(cells, POS, model).forEach(q -> size[0]++);
        return size[0];
    }

    @Test
    void extendingAndCuttingAnInsideCornerNeedsNoChangeToTheOriginalState() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var table : Oikos.TABLES) {
                var state = table.defaultBlockState();
                var model = wrap(models, atlas, table, false);
                var cells = new HashMap<BlockPos, BlockState>();
                cells.put(POS, state);
                var world = view(cells);
                for (var other : Oikos.TABLES) {
                    cells.put(POS.west(), other.defaultBlockState());
                    assertEquals(other == table ? 2 : 0, TableBlock.connections(world, POS, state));
                }
                var low = state.setValue(TableBlock.HEIGHT, TableBlock.Height.LOW);
                cells.put(POS.west(), low);
                assertEquals(0, TableBlock.connections(world, POS, state));
                assertEquals(0, TableBlock.connections(world, POS.west(), low));
                cells.put(POS.west(), state);
                cells.put(POS.north(), state);
                cells.put(POS.west().north(), low);
                int elbow = TableBlock.connections(world, POS, state);
                assertEquals(6, elbow);
                assertEquals(6 | 2 << 4, TableBlock.layout(world, state, POS, elbow));
                cells.remove(POS.north());
                cells.remove(POS.west().north());
                int straight = count(cells, model);
                cells.put(POS.west().north(), state);
                // The two edges carry no end caps, the elbow owns the return.
                assertEquals(straight, count(cells, model));
                assertTrue(TableBlock.layout(world, state, POS.west(), TableBlock.connections(
                        world, POS.west(), state)) >= 16);
                cells.remove(POS.west());
                assertEquals(0, TableBlock.connections(world, POS, state));
                assertTrue(count(cells, model) > straight);
            }
        });
    }
}

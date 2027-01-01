package com.oliver.oikos.client;

import net.minecraft.resources.ResourceLocation;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.WineRackBlock;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.renderer.Sheets;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.block.BlockModelShaper;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.level.BlockAndTintGetter;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;

import static com.oliver.oikos.client.BookshelfDoorPreviewTest.render;
import static com.oliver.oikos.client.BookshelfPreviewTest.*;
import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
import static org.junit.jupiter.api.Assertions.*;

class WineRackModelTest {
    private static final BlockPos POS = new BlockPos(-16, 63, 15);

    private static BlockAndTintGetter view(Map<BlockPos, BlockState> wall) {
        return (BlockAndTintGetter) Proxy.newProxyInstance(WineRackModelTest.class.getClassLoader(),
                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> {
                    assertEquals("getBlockState", method.getName());
                    return wall.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
                });
    }

    @Test
    void removingTheFootOrChangingTheFinishRestartsTheRun() {
        assertEquals(3, Oikos.WINE_RACKS.size());
        for (var block : Oikos.WINE_RACKS.values()) {
            assertEquals(16, block.getStateDefinition().getPossibleStates().size());
            for (var state : block.getStateDefinition().getPossibleStates()) {
                Direction front = state.getValue(FACING);
                assertEquals(front.getClockWise(), state.rotate(Rotation.CLOCKWISE_90).getValue(FACING));
                assertEquals(Mirror.LEFT_RIGHT.mirror(front), state.mirror(Mirror.LEFT_RIGHT).getValue(FACING));
                var wall = new HashMap<BlockPos, BlockState>();
                var world = view(wall);
                wall.put(POS, state);
                wall.put(POS.above(), state);
                wall.put(POS.below(), state);
                wall.put(POS.relative(front.getClockWise()), state);
                wall.put(POS.relative(front.getCounterClockWise()), state.setValue(FACING, front.getOpposite()));
                assertEquals(13, Synapheia.wineMask(world, POS, state, front));
                assertEquals(1, Synapheia.wineTier(world, POS, state, 13));
                wall.put(POS.below(2), state.cycle(WineRackBlock.OPEN));
                assertEquals(2, Synapheia.wineTier(world, POS, state, 13));
                wall.put(POS.below(), state.cycle(WineRackBlock.OPEN));
                assertEquals(13, Synapheia.wineMask(world, POS, state, front));
                wall.remove(POS.below());
                assertEquals(0, Synapheia.wineTier(world, POS, state, 9));
                assertEquals(9, Synapheia.wineMask(world, POS, state, front));
                for (var other : Oikos.WINE_RACKS.values()) if (block != other) {
                    wall.put(POS.below(), other.defaultBlockState().setValue(FACING, front));
                    assertEquals(9, Synapheia.wineMask(world, POS, state, front));
                }
                assertTrue(state.getOcclusionShape(null, POS).isEmpty());
                assertEquals(0, state.getLightBlock(null, POS));
                assertTrue(state.propagatesSkylightDown(null, POS));
                var bounds = state.getCollisionShape(null, POS).bounds();
                assertEquals(.5, (bounds.maxX - bounds.minX) * (bounds.maxY - bounds.minY) * (bounds.maxZ - bounds.minZ));
                assertEquals(state.setValue(WineRackBlock.OPEN,false).getShape(null, POS).bounds(), bounds);
            }
        }
    }

    private static final int BOTTLE = 108, GLASS = 109, PULL = 110, DIM = 111, LIT = 112;

    private static Map<BlockPos, BlockState> run(BlockPos pos, BlockState state, int row, int mask) {
        var wall = new HashMap<BlockPos, BlockState>();
        var side = state.getValue(FACING).getClockWise();
        wall.put(pos, state);
        if ((mask & 1) != 0) wall.put(pos.relative(side), state);
        if ((mask & 2) != 0) wall.put(pos.relative(side.getOpposite()), state);
        if ((mask & 8) != 0) wall.put(pos.above(), state);
        for (int i = 1; i <= row; i++) wall.put(pos.below(i), state);
        return wall;
    }

    @Test
    void allJoinsAndPosesKeepTheGlazingInItsOwnRenderPass() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(null);
            Oikos.WINE_RACKS.forEach((path, block) -> {
                int base = timberOffset(path.split("_")[0]);
                var fallback = bake(path, Direction.NORTH, atlas[base]);
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    var front = state.getValue(FACING);
                    boolean open = state.getValue(WineRackBlock.OPEN);
                    boolean lit = state.getValue(WineRackBlock.LIT);
                    var model = models.wrap(fallback, BlockModelShaper.stateToModelLocation(state), null,
                            id -> atlas[slot(id.texture().getPath())]);
                    assertTrue(SodiumTerrain.furniture(model));
                    assertTrue(model.getQuads(state, front, null).isEmpty());
                    var bounds = state.getCollisionShape(null, POS).bounds().inflate(.0001);
                    for (int row = 0; row <= 2; row++) for (int mask = 0; mask < 16; mask++) {
                        if (((mask & 4) != 0) != (row > 0)) continue;
                        var wall = run(POS, state, row, mask);
                        var world = view(wall);
                        var targets = state.getShape(world, POS).toAabbs();
                        assertEquals(mask, Synapheia.wineMask(world, POS, state, front));
                        assertEquals(row, Synapheia.wineTier(world, POS, state, mask));
                        var solid = new ArrayList<BakedQuad>();
                        var panes = new ArrayList<BakedQuad>();
                        new SodiumTerrain(world, POS, new SodiumTerrain.Scratch()).render(() -> {
                            var quads = model.getQuads(state, null, null);
                            (SodiumTerrain.glassPass() ? panes : solid).addAll(quads);
                        });
                        assertTrue(solid.stream().noneMatch(q -> q.getSprite() == atlas[GLASS]));
                        assertTrue(solid.stream().anyMatch(q -> q.getSprite() == atlas[PULL]));
                        assertTrue(solid.stream().anyMatch(q -> q.getSprite() == atlas[BOTTLE]));
                        assertEquals(8, panes.size());
                        assertEquals(2, solid.stream().filter(q -> q.getSprite() == atlas[lit ? LIT : DIM]).count());
                        assertTrue(solid.stream().noneMatch(q -> q.getSprite() == atlas[lit ? DIM : LIT]));
                        assertTrue(panes.stream().allMatch(q -> q.getSprite() == atlas[GLASS]));
                        var counts = new int[4];
                        render(wall, POS, model).forEach(q -> {
                            boolean glass = q.tag() == FurnitureMeshes.GLASS;
                            assertEquals(glass, q.material().blendMode() == BlendMode.TRANSLUCENT);
                            if (glass) counts[1]++;
                            else counts[0]++;
                            boolean lens = q.tag() == 5 || q.tag() == 6;
                            assertEquals(lens && lit, q.material().emissive());
                            if (lens && lit) assertEquals(0xf000f0, q.lightmap(0));
                            for (int i = 0; i < 4; i++) {
                                if (open && (glass || q.tag() == FurnitureMeshes.BRASS)) {
                                    float x = q.x(i), y = q.y(i), z = q.z(i);
                                    assertTrue(targets.stream().anyMatch(box -> box.contains(x,y,z)), path);
                                    double across = front.getAxis() == Direction.Axis.Z ? q.x(i) : q.z(i);
                                    double along = (q.x(i)-.5) * front.getStepX() + (q.z(i)-.5) * front.getStepZ();
                                    assertTrue(across > 0 && across < 1 && (across < .06 || across > .94));
                                    assertTrue(along > 0 && along < .5 || along < -.5 && along > -1, path);
                                } else assertTrue(bounds.contains(q.x(i), q.y(i), q.z(i)), path);
                            }
                            if (glass) {
                                double depth = (q.x(0)-.5) * front.getStepX() + (q.z(0)-.5) * front.getStepZ();
                                boolean rear = depth < -.25;
                                counts[rear ? 3 : 2]++;
                                assertTrue(rear ? depth <= -31./64 : depth >= -1./64);
                                if (open) for (int i = 0; i < 4; i++) {
                                    float u = front.getAxis() == Direction.Axis.Z ? q.x(i) : q.z(i);
                                    assertTrue(u <= 4./64 || u >= 60./64);
                                }
                            }
                        });
                        assertEquals(counts[0], solid.size());
                        assertEquals(counts[1], panes.size());
                        assertEquals(panes.size() / 2, counts[2]);
                        assertEquals(counts[2], counts[3]);
                        var first = solid.get(0);
                        assertSame(atlas[base + Synapheia.repeatTileIndex(POS.getX(), POS.getY(), POS.getZ(),
                                first.getDirection())], first.getSprite());
                    }
                }
                var item = models.wrap(fallback, new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath("oikos", path), "inventory"), null,
                        id -> atlas[slot(id.texture().getPath())]);
                var icon = item.getQuads(null, null, null);
                for (int slot : new int[]{BOTTLE, GLASS, PULL, base})
                    assertTrue(icon.stream().anyMatch(q -> q.getSprite() == atlas[slot]));
                assertSame(icon, item.getQuads(null, null, null));
            });
        });
    }

    @Test
    void sixStableLayoutsPerRowLeaveSightLinesAndKeepThePresentationAtFortyFiveDegrees() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(null);
            String name = "walnut_wine_rack";
            var state = Oikos.WINE_RACKS.get(name).defaultBlockState();
            var model = models.wrap(bake(name, Direction.NORTH, atlas[0]), BlockModelShaper.stateToModelLocation(state), null,
                    id -> atlas[slot(id.texture().getPath())]);
            var seen = new BitSet(6);
            for (int i = 0; i < 128 && seen.cardinality() < 6; i++) {
                var p = POS.east(i);
                int layout = Synapheia.wineLayout(p);
                for (Direction face : Direction.values())
                    assertNotEquals(layout, Synapheia.wineLayout(p.relative(face)));
                if (seen.get(layout)) continue;
                seen.set(layout);
                for (int row = 0; row < 3; row++) {
                    var layouts = new java.util.HashSet<Integer>();
                    for (boolean open : new boolean[]{false,true}) {
                        var wall = run(p, state.setValue(WineRackBlock.OPEN, open), row, 0);
                        var covered = new BitSet(4096);
                        var counts = new int[3];
                        boolean tilted = row == 1;
                        render(wall, p, model).forEach(q -> {
                            if (q.tag() != FurnitureMeshes.GLASS) project(q, covered);
                            if (q.tag() != FurnitureMeshes.PALETTE) return;
                            for (int v = 0; v < 4; v++) {
                                // Measure the long straight edges of the bottle body. Indigo
                                // quantizes normals to signed bytes, so use the vertices directly.
                                int next = (v + 1) & 3;
                                float dy = q.y(next) - q.y(v), dz = q.z(next) - q.z(v);
                                if (Math.hypot(dy, dz) > .245) {
                                    assertEquals(tilted ? dz : 0f, dy, 2f / 16384);
                                    counts[0]++;
                                }
                                counts[1] = 31 * counts[1] + Float.floatToIntBits(q.x(v));
                                counts[1] = 31 * counts[1] + Float.floatToIntBits(q.y(v));
                                counts[1] = 31 * counts[1] + Float.floatToIntBits(q.z(v));
                                counts[2]++;
                                assertTrue(q.z(v) > 33f / 64 && q.z(v) < 63f / 64, "Bottle clears both panels");
                            }
                        });
                        assertTrue(counts[2] > 0);
                        // Each octagonal body has two longitudinal edges on each of its eight faces.
                        assertEquals(counts[2] / (4 * 30) * 16, counts[0]);
                        assertTrue(covered.cardinality() < 4096 * .85, "Solid backing in row " + row);
                        layouts.add(counts[1]);
                    }
                    assertEquals(1, layouts.size(), "Swinging the doors must not move the bottles");
                }
            }
            assertEquals(6, seen.cardinality());
        });
    }

    @Test
    void hingedDoorsReverseAndAnIndependentLightChangePreservesTheSwing() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(null);
            String path = "oak_wine_rack";
            var block = Oikos.WINE_RACKS.get(path);
            var shut = block.defaultBlockState().setValue(FACING, Direction.NORTH);
            var open = shut.cycle(WineRackBlock.OPEN);
            var lit = open.cycle(WineRackBlock.LIT);
            var model = models.wrap(bake(path, Direction.NORTH, atlas[36]), BlockModelShaper.stateToModelLocation(shut), null,
                    id -> atlas[slot(id.texture().getPath())]);
            var wrapper = new net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel() {
                { wrapped = model; }
            };
            var motion = DoorAnimations.motion(POS, shut, open, null, 10, state -> wrapper);
            assertSame(model, motion.model);
            assertEquals(.5f, motion.swing.progress(13, .5f));
            assertTrue(motion.swing.done(17));
            var powered = DoorAnimations.motion(POS, open, lit, motion.swing, 13, state -> wrapper);
            assertSame(motion.swing, powered.swing);
            assertSame(lit, powered.target);
            var reversed = DoorAnimations.motion(POS, lit, lit.cycle(WineRackBlock.OPEN),
                    powered.swing, 14, state -> wrapper);
            assertEquals(motion.swing.progress(14, 0), reversed.swing.progress(14, 0));
            assertTrue(reversed.swing.done(18));
            assertNull(DoorAnimations.motion(POS, open, lit, null, 10, s -> fail("Light starts no animation")));
            assertNull(DoorAnimations.motion(POS, shut, open.setValue(FACING, Direction.WEST), null, 10, s -> wrapper));
        });
    }

    @Test
    void entityDrawMeetsTerrainAtBothEndsAndSwingsOutOnBothSides() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(null);
            String path = "ebony_wine_rack";
            var state = Oikos.WINE_RACKS.get(path).defaultBlockState().setValue(FACING, Direction.NORTH);
            var model = (WineRackModel) models.wrap(bake(path, Direction.NORTH, atlas[72]),
                    BlockModelShaper.stateToModelLocation(state), null, id -> atlas[slot(id.texture().getPath())]);
            var format = DefaultVertexFormat.NEW_ENTITY;
            try (var frameBuffer = new com.mojang.blaze3d.vertex.ByteBufferBuilder(65536);
                 var glassBuffer = new com.mojang.blaze3d.vertex.ByteBufferBuilder(2048)) {
            for (float progress : new float[]{0, .5f, 1}) {
                var wall = run(POS, state.setValue(WineRackBlock.OPEN, progress == 1), 1, 15);
                var stack = new PoseStack();
                var frame = new BufferBuilder(frameBuffer, VertexFormat.Mode.QUADS, format);
                var glass = new BufferBuilder(glassBuffer, VertexFormat.Mode.QUADS, format);
                model.draw(view(wall), POS, state, progress, stack, layer ->
                        layer == Sheets.solidBlockSheet() ? frame : glass, 0xf000f0);
                assertTrue(stack.clear());
                var metal = frame.buildOrThrow();
                var panes = glass.buildOrThrow();
                try {
                    var vertices = panes.vertexBuffer();
                    int stride = format.getVertexSize();
                    assertEquals(4*2*4, panes.drawState().vertexCount());
                    assertTrue(metal.drawState().vertexCount() > 0);
                    if (progress == .5f) {
                        // Front and rear pairs swing away from their own face.
                        for (int i = 0; i < 32; i++) {
                            double z = vertices.getFloat(i*stride+8);
                            assertTrue(i < 16 ? z < .5 : z > 1);
                        }
                    } else {
                        var cursor = new int[2];
                        render(wall, POS, model).forEach(q -> {
                            if (q.tag() != FurnitureMeshes.GLASS && q.tag() != FurnitureMeshes.BRASS) return;
                            int kind = q.tag() == FurnitureMeshes.GLASS ? 1 : 0;
                            var buf = kind == 1 ? vertices : metal.vertexBuffer();
                            for (int k = 0; k < 4; k++) {
                                int offset = stride * cursor[kind]++;
                                assertEquals(q.x(k), buf.getFloat(offset), .00001);
                                assertEquals(q.y(k), buf.getFloat(offset+4), .00001);
                                assertEquals(q.z(k), buf.getFloat(offset+8), .00001);
                            }
                        });
                        assertEquals(metal.drawState().vertexCount(), cursor[0]);
                        assertEquals(32, cursor[1]);
                    }
                } finally {
                    metal.close();
                    panes.close();
                }
            }
            }
        });
    }

    private static int slot(String path) {
        if (path.equals("block/wine/palette")) return BOTTLE;
        if (path.equals("block/cabinet/palette")) return 113;
        if (path.equals("block/wine/glass")) return GLASS;
        if (path.equals("block/lights/bulb")) return DIM;
        if (path.equals("block/lights/bulb_lit")) return LIT;
        if (path.equals("block/cabinet/brass")) return PULL;
        String[] parts = path.split("/");
        return timberOffset(parts[1]) + Integer.parseInt(parts[2]);
    }

    // Orthographic silhouette of the actual north-facing quads, including bottles.
    private static void project(QuadView q, BitSet covered) {
        if (Math.abs(q.faceNormal().z()) < .001) return;
        for (int y = 0; y < 64; y++) {
            float left = 1, right = 0, scan = (y + .5f) / 64;
            for (int i = 0; i < 4; i++) {
                int k = (i + 1) % 4;
                if ((q.y(i) > scan) == (q.y(k) > scan)) continue;
                float x = q.x(i) + (q.x(k) - q.x(i)) * (scan - q.y(i)) / (q.y(k) - q.y(i));
                left = Math.min(left, x);
                right = Math.max(right, x);
            }
            if (right > left) covered.set(64 * y + Math.round(left * 64), 64 * y + Math.round(right * 64));
        }
    }
}

package com.oliver.oikos.client;

import net.minecraft.resources.ResourceLocation;
import com.oliver.oikos.Oikos;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static com.oliver.oikos.client.BookshelfPreviewTest.timberOffset;
import static com.oliver.oikos.ChairBlock.HALF;
import static com.oliver.oikos.ChairBlock.TUCKED;
import static com.oliver.oikos.client.BookshelfDoorPreviewTest.render;
import static com.oliver.oikos.client.BookshelfPreviewTest.*;
import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
import static net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER;
import static org.junit.jupiter.api.Assertions.*;

class ChairModelTest {
    private static final int GILT = 108;
    private record Seam(float x, float z) {}

    private static int slot(String path) {
        if (path.equals("block/chair/gilt")) return GILT;
        int index = Integer.parseInt(path.substring(path.lastIndexOf('/')+1));
        return timberOffset(path.split("/")[1]) + index;
    }

    @Test
    void rotatedChairsKeepTheSameCarvingAndGrainOnBothRenderPaths() {
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var shapes = new HashSet<Mesh>();
            var origin = new BlockPos(-27, 65, 41);
            var tiles = new HashSet<String>();
            for (var block : Oikos.CHAIRS) {
                int base = timberOffset(block.wood());
                for (Direction front : Direction.Plane.HORIZONTAL) {
                    int faces = 0;
                    var feet = new HashSet<Integer>();
                    var kinds = new HashSet<Integer>();
                    var keyBevels = new HashSet<Direction>();
                    var lowerSeam = new HashSet<Seam>();
                    var upperSeam = new HashSet<Seam>();
                    boolean[] reachesTop = {false};
                    for (var half : DoubleBlockHalf.values()) {
                        boolean upper = half == UPPER;
                        var state = block.defaultBlockState().setValue(FACING, front).setValue(HALF, half);
                        var pos = upper ? origin.above() : origin;
                        var fallback = bake(block.path() + "_" + half.getSerializedName(), front, sprites[base]);
                        var model = assertInstanceOf(ChairModel.class,
                                models.wrap(fallback, BlockModelShaper.stateToModelLocation(state), null, id -> {
                                    String path = id.texture().getPath();
                                    assertTrue(tiles.add(path));
                                    return sprites[slot(path)];
                                }));
                        assertTrue(SodiumTerrain.furniture(model));
                        shapes.add(model.body);
                        var baked = new ArrayList<BakedQuad>();
                        new SodiumTerrain(null, pos).render(() -> baked.addAll(model.getQuads(state, null, null)));
                        assertTrue(model.getQuads(state, front, null).isEmpty());
                        int[] count = {0};
                        var bounds = state.getShape(null, pos).bounds();
                        render(Map.of(pos, state), pos, model).forEach(q -> {
                            assertTrue(q.faceNormal().isFinite());
                            assertEquals(1, q.faceNormal().length(), .015);
                            kinds.add(q.tag());
                            boolean gilt = q.tag() == FurnitureMeshes.PALETTE;
                            // The Greek key sits between the palmette and the crown.
                            // A flat strip would give every turn the same reflection.
                            if (gilt && upper && q.lightFace() == front && q.y(0) > .18 && q.y(0) < .32) {
                                var n = q.faceNormal();
                                var right = front.getClockWise();
                                float across = n.x() * right.getStepX() + n.z() * right.getStepZ();
                                assertTrue(Math.abs(across) > .2 || Math.abs(n.y()) > .2);
                                if (Math.abs(across) > .2) keyBevels.add(across > 0 ? right : right.getOpposite());
                                if (Math.abs(n.y()) > .2) keyBevels.add(n.y() > 0 ? Direction.UP : Direction.DOWN);
                            }
                            int timber = q.tag() == FurnitureMeshes.INLAY ? timberOffset(Oikos.inlayWood(block.wood())) : base;
                            int slot = gilt ? GILT : timber + Synapheia.repeatTileIndex(
                                    pos.getX(), pos.getY(), pos.getZ(), q.lightFace());
                            assertSame(sprites[slot], baked.get(count[0]++).getSprite());
                            for (int i=0; i<4; i++) {
                                float x = q.x(i), y = q.y(i), z = q.z(i);
                                assertTrue(x >= bounds.minX && x <= bounds.maxX && z >= bounds.minZ && z <= bounds.maxZ,
                                        block::path);
                                assertTrue(y >= 0 && y <= bounds.maxY, block::path);
                                double forward = (x - .5)*front.getStepX() + (z - .5)*front.getStepZ();
                                if (upper && y > .2) assertTrue(forward < -.18, block::path);
                                if (upper && y == bounds.maxY) reachesTop[0] = true;
                                if (upper && y == 0) upperSeam.add(new Seam(x, z));
                                if (!upper && y == 1) lowerSeam.add(new Seam(x, z));
                                if (!upper && y == 0) feet.add((x > .5 ? 1 : 0) + (z > .5 ? 2 : 0));
                                if (gilt) {
                                    assertTrue(q.u(i)*SLOTS > GILT && q.u(i)*SLOTS < GILT+1);
                                    assertTrue(q.v(i) > 0 && q.v(i) < 1);
                                } else {
                                    assertEquals(slot + Synapheia.u(q.lightFace(), x, z), q.u(i)*SLOTS, .003);
                                    assertEquals(Synapheia.v(q.lightFace(), y, z), q.v(i), .003);
                                }
                            }
                        });
                        assertEquals(baked.size(), count[0]);
                        faces += count[0];

                        var tucked = state.setValue(TUCKED, true);
                        var pushed = assertInstanceOf(ChairModel.class, models.wrap(
                                bake(block.path() + "_" + half.getSerializedName() + "_tucked", front, sprites[base]),
                                BlockModelShaper.stateToModelLocation(tucked), null, id -> sprites[slot(id.texture().getPath())]));
                        assertSame(model.body, pushed.body);
                        var moved = new ArrayList<BakedQuad>();
                        new SodiumTerrain(null, pos, new SodiumTerrain.Scratch()).render(
                                () -> moved.addAll(pushed.getQuads(tucked, null, null)));
                        assertEquals(baked.size(), moved.size());
                        boolean throne = block.design().equals("thronos");
                        float step = (throne ? 5 : 26) / 64f;
                        float[] protrusion = {0};
                        count[0] = 0;
                        render(Map.of(pos, tucked), pos, pushed).forEach(q -> {
                            var original = baked.get(count[0]);
                            var actual = moved.get(count[0]++);
                            assertSame(original.getSprite(), actual.getSprite());
                            assertEquals(original.getDirection(), actual.getDirection());
                            for (int i = 0; i < 4; i++) {
                                float x = q.x(i) - .5f, z = q.z(i) - .5f;
                                float reach = x * front.getStepX() + z * front.getStepZ() - .5f;
                                if (reach <= 0) continue;
                                protrusion[0] = Math.max(protrusion[0], reach);
                                assertTrue(!upper && !throne && q.y(i) <= 45 / 64f, block::path);
                                float across = z * front.getStepX() - x * front.getStepZ();
                                assertTrue(Math.abs(across) < (32 - 4.75) / 64, block::path);
                            }
                            // The grain, colour, normals and light remain fixed on the
                            // chair. Only world X and Z change on either renderer.
                            int[] expected = original.getVertices().clone();
                            for (int i = 0; i < expected.length; i += 8) {
                                expected[i] = shifted(expected[i], step * front.getStepX());
                                expected[i + 2] = shifted(expected[i + 2], step * front.getStepZ());
                            }
                            assertArrayEquals(expected, actual.getVertices());
                            assertArrayEquals(expected, q.toBakedQuad(original.getSprite()).getVertices());
                        });
                        assertEquals(baked.size(), count[0]);
                        if (!upper && !throne) assertTrue(protrusion[0] >= 22 / 64f, block::path);
                    }
                    assertTrue(reachesTop[0], block::path);
                    assertFalse(lowerSeam.isEmpty());
                    assertEquals(lowerSeam, upperSeam, block::path);
                    assertEquals(4, feet.size());
                    assertEquals(switch (block.design()) {
                        case "thronos" -> Set.of(FurnitureMeshes.WOOD, FurnitureMeshes.INLAY, FurnitureMeshes.PALETTE);
                        case "georgian", "gothic", "shell" -> Set.of(FurnitureMeshes.WOOD, FurnitureMeshes.INLAY);
                        default -> Set.of(FurnitureMeshes.WOOD);
                    }, kinds);
                    if (block.design().equals("thronos")) {
                        assertEquals(Set.of(Direction.UP, Direction.DOWN, front.getClockWise(),
                                front.getCounterClockWise()), keyBevels);
                    }
                    assertTrue(faces <= 900, block::path);
                }
            }
            assertEquals(40, shapes.size());
            assertEquals(109, tiles.size());
        });
    }

    private static int shifted(int value, float offset) {
        return Float.floatToRawIntBits(Float.intBitsToFloat(value) + offset);
    }

    @Test
    void hotbarUsesASmallerCachedSilhouette() {
        withAtlas(sprites -> {
            var models = new OikosClient.Models(null);
            for (var block : Oikos.CHAIRS) {
                int base = timberOffset(block.wood());
                var item = models.wrap(bake(block.path(), Direction.NORTH, sprites[base]),
                        new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath("oikos", block.path()), "inventory"), null,
                        id -> sprites[slot(id.texture().getPath())]);
                assertTrue(((net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel) item).isVanillaAdapter());
                var quads = item.getQuads(null, null, null);
                assertSame(quads, item.getQuads(null, null, null));
                assertTrue(quads.stream().anyMatch(q -> q.getSprite() == sprites[base]));
                assertTrue(quads.size() <= 190, block::path);
                assertEquals(!block.design().equals("klismos"),
                        quads.stream().anyMatch(q -> q.getSprite() == sprites[timberOffset(Oikos.inlayWood(block.wood()))]));
                assertEquals(block.design().equals("thronos"),
                        quads.stream().anyMatch(q -> q.getSprite() == sprites[GILT]));
            }
        });
    }
}

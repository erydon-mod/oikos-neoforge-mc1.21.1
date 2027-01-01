package com.oliver.oikos.client;

import net.minecraft.resources.ResourceLocation;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.ShallowStairsBlock;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.oliver.oikos.client.BookshelfDoorPreviewTest.render;
import static com.oliver.oikos.client.BookshelfPreviewTest.bake;
import static com.oliver.oikos.client.BookshelfPreviewTest.withAtlas;
import static org.junit.jupiter.api.Assertions.*;

class PolishedModelTest {
    private static final BlockPos POS = new BlockPos(-19, -61, 7);

    @Test
    void everyPlacedShapeHasConsistentWindingAndBothRenderersProjectTheSameGrain() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            assertEquals(21, Oikos.POLISHED.size());
            assertEquals(21, Oikos.PARQUET.size());
            var finishes = Map.of("oak", 0, "walnut", 36, "oak_herringbone", 72, "walnut_herringbone", 108,
                    "basketweave", 144, "oak_floorboards", 180, "walnut_floorboards", 216,
                    "ebony", 252, "ebony_herringbone", 288, "ebony_floorboards", 324);
            var blocks = new java.util.LinkedHashMap<>(Oikos.POLISHED);
            blocks.putAll(Oikos.PARQUET);
            blocks.forEach((name, block) -> {
                var base = bake("oak_polished_block", Direction.NORTH, atlas[0]);
                var folder = finishes.keySet().stream().filter(f -> name.startsWith(f + "_polished_")
                        || name.equals(f + "_block") || name.equals(f + "_layer") || name.equals(f + "_stairs"))
                        .findFirst().orElseThrow();
                int offset = finishes.get(folder);
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    var model = assertInstanceOf(PolishedModel.class, models.wrap(base, BlockModelShaper.stateToModelLocation(state),
                            null, id -> {
                                String path = id.texture().getPath();
                                int index = Integer.parseInt(path.substring(path.lastIndexOf('/')+1));
                                assertTrue(path.startsWith("block/" + folder + "/"), path);
                                return atlas[index + offset];
                            }));
                    assertTrue(SodiumTerrain.furniture(model));
                    var raw = render(Map.of(POS, state), POS, model);
                    int[] counts = new int[7];
                    var area = new Vector3f();
                    raw.forEach(q -> {
                        Direction face = q.lightFace();
                        counts[q.cullFace() == null ? 6 : q.cullFace().ordinal()]++;
                        boolean lip = false;
                        for (int i = 0; i < 4; i++) lip |= q.y(i) < 0;
                        if (lip) assertNull(q.cullFace());
                        int dy = lip && face.getAxis().isHorizontal() ? -1 : 0;
                        var sprite = atlas[offset + Synapheia.repeatTileIndex(POS.getX(), POS.getY()+dy, POS.getZ(), face)];
                        for (int i = 0; i < 4; i++) {
                            assertEquals(sprite.getU(Synapheia.u(face, q.x(i), q.z(i))), q.u(i));
                            assertEquals(sprite.getV(Synapheia.v(face, q.y(i)-dy, q.z(i))), q.v(i));
                        }
                        var diagonal = new Vector3f(q.x(2)-q.x(0), q.y(2)-q.y(0), q.z(2)-q.z(0))
                                .cross(q.x(3)-q.x(1), q.y(3)-q.y(1), q.z(3)-q.z(1));
                        assertTrue(diagonal.dot(face.getStepX(), face.getStepY(), face.getStepZ()) > 0);
                        area.add(diagonal);
                    });
                    assertEquals(0, area.length(), 1e-6, state::toString);
                    new SodiumTerrain(null, POS).render(() -> {
                        for (int i = 0; i < 7; i++) {
                            Direction side = i == 6 ? null : Direction.values()[i];
                            var faces = model.getQuads(state, side, null);
                            assertSame(faces, model.getQuads(state, side, null));
                            assertEquals(counts[i], faces.size());
                            for (var q : faces) {
                                int[] data = q.getVertices();
                                boolean below = false;
                                for (int j = 0; j < 4; j++) below |= Float.intBitsToFloat(data[8*j+1]) < 0;
                                int y = POS.getY() - (below && q.getDirection().getAxis().isHorizontal() ? 1 : 0);
                                int tile = Synapheia.repeatTileIndex(POS.getX(), y, POS.getZ(), q.getDirection());
                                assertSame(atlas[offset+tile], q.getSprite());
                            }
                        }
                    });
                }
            });
        });
    }

    @Test
    void shallowUndersidesRiseOneInTwoAndMeetOnTheCornerDiagonal() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var base = bake("oak_polished_block", Direction.NORTH, atlas[0]);
            Oikos.POLISHED.forEach((name, block) -> {
                if (!(block instanceof ShallowStairsBlock section)) return;
                var icon = models.wrap(base, new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath("oikos", name), "inventory"), null, id -> atlas[0]);
                assertTrue(((net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel) icon).isVanillaAdapter());
                assertFalse(icon.getQuads(null, null, null).isEmpty());
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    var facing = state.getValue(StairBlock.FACING);
                    var shape = state.getValue(StairBlock.SHAPE);
                    var faces = PolishedGeometry.of(state).stream().filter(f -> f.side() == Direction.DOWN).toList();
                    assertEquals(shape == StairsShape.STRAIGHT ? 1 : 2, faces.size());
                    for (var f : faces) {
                        assertNull(f.cull());
                        for (var p : new PolishedGeometry.Point[]{f.a(), f.b(), f.c(), f.d()}) {
                            float run = along(facing, p);
                            float left = along(facing.getCounterClockWise(), p);
                            float height = switch (shape) {
                                case INNER_LEFT -> Math.max(run, left);
                                case INNER_RIGHT -> Math.max(run, 1-left);
                                case OUTER_LEFT -> Math.min(run, left);
                                case OUTER_RIGHT -> Math.min(run, 1-left);
                                case STRAIGHT -> run;
                            };
                            assertEquals(height*.5f - (section.upper() ? 0 : .5f), p.y());
                        }
                    }
                }
            });
        });
    }

    private static float along(Direction facing, PolishedGeometry.Point p) {
        return .5f + (p.x()-.5f)*facing.getStepX() + (p.z()-.5f)*facing.getStepZ();
    }
}

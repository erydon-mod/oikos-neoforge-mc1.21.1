package com.oliver.oikos.client;

import net.minecraft.resources.ResourceLocation;
import com.oliver.oikos.BedroomFurniture;
import com.oliver.oikos.DebugStickProperties;
import com.oliver.oikos.DressingTableBlock;
import com.oliver.oikos.FourPosterBedBlock;
import com.oliver.oikos.MirrorBlock;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.PanellingBlock;
import com.oliver.oikos.SilkColour;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.oliver.oikos.client.BookshelfDoorPreviewTest.render;
import static com.oliver.oikos.client.BookshelfPreviewTest.bake;
import static com.oliver.oikos.client.BookshelfPreviewTest.withAtlas;
import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
import static org.junit.jupiter.api.Assertions.*;

class BedroomModelTest {
    private static final BlockPos POS = new BlockPos(-16, 79, 15);
    private static final int SILVER = 9; // OIK1 material number

    @Test
    void bothWoodsAndEveryStructuralStateRenderInsideTheirOwnCells() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (BedroomFurniture piece : Oikos.BEDROOM) {
                var block = (Block) piece;
                var fallback = bake(piece.path(), Direction.NORTH, atlas[0]);
                var item = new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath("oikos", piece.path()), "inventory");
                var icon = models.wrap(fallback, item, null, id -> atlas[0]);
                assertInstanceOf(BedroomModel.class, icon);
                assertTrue(((net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel) icon).isVanillaAdapter());
                assertFalse(icon.getQuads(null, null, null).isEmpty());
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    var model = models.wrap(fallback, BlockModelShaper.stateToModelLocation(state), null, id -> atlas[0]);
                    assertTrue(SodiumTerrain.furniture(model), state::toString);
                    var controls = DebugStickProperties.visible(block.getStateDefinition().getProperties(), state,
                            EmptyBlockGetter.INSTANCE, POS);
                    boolean bed = block instanceof FourPosterBedBlock;
                    assertEquals(bed ? List.of(FourPosterBedBlock.BEDDING) : List.of(FACING), List.copyOf(controls));
                    // Colour changes reuse geometry. Exercise those separately below.
                    if (bed && state.getValue(FourPosterBedBlock.BEDDING) != block.defaultBlockState().getValue(FourPosterBedBlock.BEDDING)) continue;
                    var baked = model.getQuads(state, null, null);
                    assertFalse(baked.isEmpty(), state::toString);
                    int[] count = {0};
                    render(Map.of(POS, state), POS, model).forEach(q -> {
                        ++count[0];
                        assertTrue(q.faceNormal().isFinite());
                        // Indigo stores normals as three signed bytes.
                        assertEquals(1f, q.faceNormal().length(), .015f, state::toString);
                        for (int i = 0; i < 4; i++) {
                            assertTrue(q.x(i) >= 0 && q.x(i) <= 1 && q.y(i) >= 0 && q.y(i) <= 1
                                    && q.z(i) >= 0 && q.z(i) <= 1, state::toString);
                        }
                    });
                    assertEquals(baked.size(), count[0]);
                }
            }
        });
    }

    @Test
    void eachBeddingChoiceSelectsItsOwnPairOfSwatches() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var piece : Oikos.BEDROOM) if (piece instanceof FourPosterBedBlock bed) {
                var fallback = bake(piece.path(), Direction.NORTH, atlas[0]);
                for (var option : SilkColour.values()) {
                    var state = bed.defaultBlockState().setValue(FourPosterBedBlock.BEDDING, option);
                    var model = models.wrap(fallback, BlockModelShaper.stateToModelLocation(state), null, id -> {
                        String path = id.texture().getPath();
                        for (var dye : SilkColour.values()) {
                            if (path.equals("block/" + dye.path(false))) return atlas[1 + 2 * dye.ordinal()];
                            if (path.equals("block/" + dye.path(true))) return atlas[2 + 2 * dye.ordinal()];
                        }
                        return atlas[0];
                    });
                    var quads = model.getQuads(state, null, null);
                    assertTrue(quads.stream().anyMatch(q -> q.getSprite() == atlas[1 + 2 * option.ordinal()]));
                    assertTrue(quads.stream().anyMatch(q -> q.getSprite() == atlas[2 + 2 * option.ordinal()]));
                    int[] tags = {0};
                    render(Map.of(POS, state), POS, model).forEach(q -> {
                        if (q.tag() >= 11) tags[0] |= 1 << (q.tag() - 11);
                    });
                    assertEquals(3 << (option.ordinal() * 2), tags[0]);
                }
            }
        });
    }

    @Test
    void joinedMeshesFillOnlyConnectedEdgesAndRemainWithinOneBlock() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var piece : Oikos.BEDROOM) {
                if (piece instanceof MirrorBlock) continue;
                var block = (Block) piece;
                var fallback = bake(piece.path(), Direction.NORTH, atlas[0]);
                for (var front : Direction.Plane.HORIZONTAL) {
                    var facing = piece instanceof FourPosterBedBlock ? front.getOpposite() : front;
                    var state = block.defaultBlockState().setValue(FACING, facing);
                    var model = models.wrap(fallback, BlockModelShaper.stateToModelLocation(state), null, id -> atlas[0]);
                    var left = front.getClockWise();
                    boolean dressingTable = piece instanceof DressingTableBlock;
                    for (int mask = dressingTable ? 0 : 1; mask <= 3; mask++) {
                        var room = new HashMap<BlockPos, BlockState>();
                        room.put(POS, state);
                        if ((mask & 1) != 0) room.put(POS.relative(left), state);
                        if ((mask & 2) != 0) room.put(POS.relative(left.getOpposite()), state);
                        int[] touched = {0};
                        float[] top = {0};
                        render(room, POS, model).forEach(q -> {
                            assertTrue(q.faceNormal().isFinite());
                            for (int i = 0; i < 4; i++) {
                                double u = (q.x(i)-.5)*left.getStepX() + (q.z(i)-.5)*left.getStepZ();
                                assertTrue(Math.abs(u) <= .5);
                                if (u == .5) touched[0] |= 1;
                                if (u == -.5) touched[0] |= 2;
                                top[0] = Math.max(top[0], q.y(i));
                            }
                        });
                        assertEquals(mask, touched[0], piece.path());
                        if (dressingTable) assertEquals(1, top[0], piece.path());
                    }
                }
            }
        });
    }

    @Test
    void glassHasOneOutwardFaceAndOnlyExposedEdgesCarryFrame() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var piece : Oikos.BEDROOM) {
                if (!(piece instanceof MirrorBlock mirror)) continue;
                var fallback = bake(mirror.path(), Direction.NORTH, atlas[0]);
                for (var front : Direction.Plane.HORIZONTAL) {
                    var state = mirror.defaultBlockState().setValue(FACING, front);
                    var model = models.wrap(fallback, BlockModelShaper.stateToModelLocation(state), null, id -> atlas[0]);
                    var left = front.getClockWise();
                    var sides = List.of(left, left.getOpposite(), Direction.DOWN, Direction.UP);
                    for (int mask = 0; mask < 16; mask++) {
                        var room = new HashMap<BlockPos, BlockState>();
                        room.put(POS, state);
                        for (int i = 0; i < 4; i++) {
                            if ((mask & 1 << i) != 0) room.put(POS.relative(sides.get(i)), state);
                        }
                        int[] glass = {0}, edges = {0};
                        render(room, POS, model).forEach(q -> {
                            if (q.tag() != SILVER) return;
                            glass[0]++;
                            assertEquals(front, q.lightFace());
                            for (int i = 0; i < 4; i++) {
                                double x = q.x(i)-.5, z = q.z(i)-.5;
                                assertEquals(-.5 + 2/64., front.getStepX()*x + front.getStepZ()*z, .0001);
                                double u = x*left.getStepX()+z*left.getStepZ();
                                if (u == .5) edges[0] |= 1;
                                if (u == -.5) edges[0] |= 2;
                                if (q.y(i) == 0) edges[0] |= 4;
                                if (q.y(i) == 1) edges[0] |= 8;
                            }
                        });
                        assertEquals(1, glass[0], piece.path());
                        assertEquals(mask, edges[0], piece.path());
                        if (mask == 15) {
                            // Four adjoining rails with missing diagonals need four mitres.
                            int[] faces = {0, 0};
                            render(room, POS, model).forEach(q -> faces[0]++);
                            for (var side : List.of(left, left.getOpposite())) {
                                room.put(POS.relative(side).above(), state);
                                room.put(POS.relative(side).below(), state);
                            }
                            render(room, POS, model).forEach(q -> faces[1]++);
                            assertTrue(faces[0] > faces[1] + 4 * 30);
                            assertTrue(faces[1] <= 3); // silver and back only
                        }
                    }
                }
            }
        });
    }

    @Test
    void matchingFramesOnlyJoinOnTheSameWallPlane() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var mirror = (MirrorBlock) Oikos.BEDROOM.stream().filter(MirrorBlock.class::isInstance).findFirst().orElseThrow();
            var state = mirror.defaultBlockState().setValue(FACING, Direction.NORTH);
            var panel = Oikos.PANELLING.get(0).defaultBlockState().setValue(FACING, Direction.NORTH);
            var model = models.wrap(bake(mirror.path(), Direction.NORTH, atlas[0]), BlockModelShaper.stateToModelLocation(state),
                    null, id -> atlas[0]);
            var room = new HashMap<BlockPos, BlockState>();
            room.put(POS, state);
            room.put(POS.east(), state);
            room.put(POS.west(), state.setValue(FACING, Direction.SOUTH));
            for (int layers = 1; layers <= 8; layers++) {
                room.put(POS.south(), panel.setValue(PanellingBlock.LAYERS, layers));
                double depth = 62/64. + (8-layers)/8.;
                boolean joined = layers == 8;
                render(room, POS, model).forEach(q -> {
                    if (q.tag() != SILVER) return;
                    float maxX = 0;
                    for (int i = 0; i < 4; i++) {
                        assertEquals(depth, q.z(i), .0001);
                        assertTrue(q.x(i) > 0);
                        maxX = Math.max(maxX, q.x(i));
                    }
                    assertEquals(joined, maxX == 1);
                });
            }
        });
    }
}

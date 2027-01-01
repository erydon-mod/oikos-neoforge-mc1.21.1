package com.oliver.oikos.client;

import net.minecraft.resources.ResourceLocation;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.RailingBlock;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static com.oliver.oikos.client.BookshelfDoorPreviewTest.render;
import static com.oliver.oikos.client.BookshelfPreviewTest.bake;
import static com.oliver.oikos.client.BookshelfPreviewTest.withAtlas;
import static org.junit.jupiter.api.Assertions.*;

class RailingModelTest {
    private static final BlockPos P = new BlockPos(15, 63, -16);

    @Test void onePlacedModelPerFinishAndACappedInventoryRun() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            assertEquals(6, Oikos.RAILINGS.stream().filter(b -> !b.timber()).count());
            for (var block : Oikos.RAILINGS) {
                if (block.timber()) continue;
                var base = bake(block.path(), Direction.NORTH, atlas[0]);
                var sprite = block.metal().equals("iron") ? atlas[1] : atlas[2];
                var model = models.wrap(base, BlockModelShaper.stateToModelLocation(block.defaultBlockState()), null,
                        id -> switch (id.texture().getPath()) {
                            case "block/lights/iron" -> atlas[1];
                            case "block/cabinet/brass" -> atlas[2];
                            default -> throw new AssertionError(id);
                        });
                assertTrue(SodiumTerrain.furniture(model));
                assertFalse(((net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel) model).isVanillaAdapter());
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    assertSame(model, models.wrap(base, BlockModelShaper.stateToModelLocation(state), null, id -> fail()));
                }
                var id = new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath("oikos", block.path()), "inventory");
                var icon = models.wrap(base, id, null, ignored -> fail());
                assertTrue(((net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel) icon).isVanillaAdapter());
                var quads = icon.getQuads(null, null, null);
                assertSame(quads, icon.getQuads(null, null, null));
                assertFalse(quads.isEmpty());
                for (var q : quads) {
                    assertSame(sprite, q.getSprite());
                    for (int i = 0; i < 4; i++) for (int j = 0; j < 3; j++) {
                        float value = at(q, i, j);
                        assertTrue(value >= 0 && value <= 1);
                    }
                }
                for (var side : List.of(Direction.WEST, Direction.EAST)) {
                    assertTrue(quads.stream().anyMatch(q -> q.getDirection() == side
                            && java.util.stream.IntStream.range(0,4).allMatch(i -> at(q,i,0) == (side == Direction.WEST ? 0 : 1))));
                }
            }
        });
    }

    @Test void inventoryViewsShowTheFullRunAtANearFrontalAngle() throws Exception {
        for (String metal : List.of("bronze","iron")) for (String style : List.of("modern","georgian","gothic")) {
            var path = "/assets/oikos/models/item/" + metal + "_" + style + "_railing.json";
            try (var reader = new InputStreamReader(getClass().getResourceAsStream(path), StandardCharsets.UTF_8)) {
                var gui = BlockModel.fromStream(reader).getTransforms().gui;
                assertTrue(gui.rotation.x > 0 && gui.rotation.x < 30);
                assertTrue(gui.rotation.y >= 180 && gui.rotation.y < 205);
                assertTrue(gui.scale.x >= .78 && gui.scale.x < 1);
            }
        }
    }

    @Test void sodiumAndFabricAgreeAcrossSectionEdgesAndUnevenStacks() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var block : Oikos.RAILINGS) {
                if (block.timber()) continue;
                var state = block.defaultBlockState();
                var model = models.wrap(bake(block.path(), Direction.NORTH, atlas[0]), BlockModelShaper.stateToModelLocation(state),
                        null, ignored -> atlas[3]);
                var room = new HashMap<BlockPos, BlockState>();
                room.put(P, state);
                var world = view(room);
                for (int arm = 0; arm < 16; arm++) {
                    var other = P.offset(RailingBlock.dx(arm), 0, RailingBlock.dz(arm));
                    room.put(other, state);
                    assertEquals(1 << arm, RailingBlock.layout(world, P, state).arms());
                    for (int level = 0; level < 3; level++) {
                        if (level == 1) room.put(P.above(), state);
                        if (level == 2) room.put(other.above(), state);
                        var terrain = new SodiumTerrain(world, P);
                        terrain.render(() -> {
                            var quads = model.getQuads(state, null, null);
                            assertSame(quads, model.getQuads(state, null, null));
                            int[] index = {0};
                            render(room, P, model).forEach(q -> {
                                var vanilla = quads.get(index[0]++);
                                assertSame(atlas[3], vanilla.getSprite());
                                assertArrayEquals(q.toBakedQuad(atlas[3]).getVertices(), vanilla.getVertices());
                                assertEquals(1, q.faceNormal().length(), .015);
                                for (int i = 0; i < 4; i++) {
                                    assertTrue(q.u(i) > atlas[3].getU0() && q.u(i) < atlas[3].getU1());
                                    assertTrue(q.v(i) > atlas[3].getV0() && q.v(i) < atlas[3].getV1());
                                }
                            });
                            assertEquals(quads.size(), index[0]);
                        });
                    }
                    room.remove(P.above());
                    room.remove(other.above());
                    room.remove(other);
                }
            }
        });
    }

    @Test void originalWallComponentsUseTheSameSynapheiaGridInBothRenderers() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var walls = Oikos.RAILINGS.stream().filter(RailingBlock::timber).toList();
            assertEquals(3, walls.size());
            for (var block : walls) {
                var base = bake(block.path(), Direction.NORTH, atlas[0]);
                var state = block.defaultBlockState();
                String prefix = "block/" + block.material() + "/";
                var model = models.wrap(base, BlockModelShaper.stateToModelLocation(state), null, id -> {
                    String path = id.texture().getPath();
                    assertTrue(path.startsWith(prefix));
                    return atlas[Integer.parseInt(path.substring(prefix.length()))];
                });
                assertTrue(SodiumTerrain.furniture(model));
                for (var s : block.getStateDefinition().getPossibleStates()) {
                    assertSame(model, models.wrap(base, BlockModelShaper.stateToModelLocation(s), null, id -> fail()));
                }
                var id = new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath("oikos", block.path()), "inventory");
                var icon = models.wrap(base,id,null,ignored -> fail());
                assertEquals(437,icon.getQuads(null,null,null).size());
                var room = new HashMap<BlockPos, BlockState>();
                var world = view(room);
                for (int arm = -1; arm < 16; arm++) {
                    room.clear();
                    room.put(P,state);
                    if (arm>=0) room.put(P.offset(RailingBlock.dx(arm),0,RailingBlock.dz(arm)),state);
                    var terrain = new SodiumTerrain(world,P);
                    terrain.render(() -> {
                        var quads = model.getQuads(state,null,null);
                        assertFalse(quads.isEmpty());
                        int[] index = {0};
                        render(room,P,model).forEach(q -> {
                            var vanilla = quads.get(index[0]++);
                            var sprite = vanilla.getSprite();
                            assertEquals(1, q.faceNormal().length(), .015);
                            assertArrayEquals(q.toBakedQuad(sprite).getVertices(), vanilla.getVertices());
                            for (int i=0;i<4;i++) {
                                assertTrue(q.u(i)>=sprite.getU0()-.00001 && q.u(i)<=sprite.getU1()+.00001);
                                assertTrue(q.v(i)>=sprite.getV0()-.00001 && q.v(i)<=sprite.getV1()+.00001);
                            }
                            if (room.size()==1) assertSame(atlas[Synapheia.repeatTileIndex(
                                    P.getX(),P.getY(),P.getZ(),q.lightFace())],sprite);
                        });
                        assertEquals(quads.size(), index[0]);
                    });
                }
            }
        });
    }

    private static BlockAndTintGetter view(Map<BlockPos, BlockState> blocks) {
        return (BlockAndTintGetter) Proxy.newProxyInstance(RailingModelTest.class.getClassLoader(),
                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> {
                    assertEquals("getBlockState", method.getName());
                    return blocks.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
                });
    }

    @Test void wallFlightsUseTheAuthoredFullModelsAndCutTheirGrainAtEachTileEdge() {
        withAtlas(atlas -> {
            var walls = new GeorgianWallMeshes(IndigoRenderer.INSTANCE);
            for (int arm=0;arm<4;arm++) for (int base=-1;base<=1;base++) {
                int rise = base == 0 ? 8 : 4;
                int back = arm ^ 2;
                long up = (long)rise << (8*arm), down = (-rise & 255L) << (8*back);
                for (int end=0;end<3;end++) {
                    String name = switch (end) {
                        case 0 -> base == 0 ? "45" : base == 1 ? "27_lower" : "27_upper";
                        case 1 -> base == 0 ? "45_onramp" : "27_lower_onramp";
                        default -> base == 0 ? "45_offramp" : "27_upper_offramp";
                    };
                    int arms = (end == 2 ? 0 : 1 << arm) | (end == 1 ? 0 : 1 << back);
                    long grade = end == 0 ? up | down : end == 1 ? up : down;
                    var layout = new RailingBlock.Layout(arms,grade,end==0?base*2:0,true,true,false);
                    var output = new SodiumTerrain.Quads(null,512);
                    walls.emit(layout,atlas,P,output.editor(walls.renderer),output);
                    var source = walls.group("wall/"+name)[arm ^ 2];
                    int[] index = {0};
                    source.forEach(q -> {
                        var baked = output.get(index[0]++);
                        int tag = q.tag();
                        var sprite = atlas[Synapheia.repeatTileIndex(P.getX() + (byte)(tag>>8),
                                P.getY() + (byte)(tag>>16),P.getZ() + (byte)(tag>>24),q.lightFace())];
                        assertSame(sprite,baked.getSprite());
                        assertTrue(q.faceNormal().isFinite());
                        for (int i=0;i<4;i++) {
                            assertEquals(q.x(i),at(baked,i,0));
                            assertEquals(q.y(i),at(baked,i,1));
                            assertEquals(q.z(i),at(baked,i,2));
                            assertTrue(q.u(i)>=-.001 && q.u(i)<=16.001,name);
                            assertTrue(q.v(i)>=-.001 && q.v(i)<=16.001,name);
                        }
                    });
                    assertEquals(index[0],output.size());
                }
            }
        });
    }

    @Test void rampShoesMeetTheSlopeAtEveryCornerAndLeaveTheStemUpright() {
        withAtlas(atlas -> {
            var library = new FurnitureMeshes(IndigoRenderer.INSTANCE, "/assets/oikos/railings/meshes.bin.gz", null);
            for (String style : List.of("modern", "georgian", "gothic")) {
                var parts = new RailingModel.Parts(library, style, atlas[0]);
                for (int base = -6; base < 0; base+=2) for (var uphill : Direction.Plane.HORIZONTAL) {
                    var layout = new RailingBlock.Layout(0, 0, base, true, true, true);
                    var flat = parts.bake(layout, null);
                    var slope = parts.bake(layout, uphill);
                    assertEquals(flat.size(), slope.size());
                    int seated = 0;
                    for (int j = 0; j < flat.size(); j++) for (int i = 0; i < 4; i++) {
                        var q = flat.get(j);
                        float height = at(q, i, 1);
                        if (height == base * .125f) {
                            double offset = (at(q,i,0)-.5)*uphill.getStepX() + (at(q,i,2)-.5)*uphill.getStepZ();
                            assertEquals(height + offset*(base == -4 ? 1 : .5), at(slope.get(j),i,1), 1e-6);
                            seated++;
                        } else if (height >= base * .125f + 10f / 64) {
                            assertEquals(height, at(slope.get(j),i,1));
                        }
                    }
                    assertTrue(seated >= 4);
                }
            }
        });
    }

    @Test void halfSpansMeetOnEveryAxisAndOnAllEighthBlockGrades() {
        withAtlas(atlas -> {
            var library = new FurnitureMeshes(IndigoRenderer.INSTANCE, "/assets/oikos/railings/meshes.bin.gz", null);
            for (String style : List.of("modern", "georgian", "gothic")) {
                var parts = new RailingModel.Parts(library, style, atlas[0]);
                for (int arm = 0; arm < 16; arm++) {
                    int max = arm < 4 ? 8 : 7;
                    for (int rise = -max; rise <= max; rise++) {
                        var left = seam(parts, arm, rise, false);
                        var right = seam(parts, arm ^ 2, -rise, false);
                        assertEquals(left, right, style + " arm " + arm + " rise " + rise);
                    }
                    if (arm < 4) {
                        var section = seam(parts,arm,0,false);
                        for (int extension=0;extension<=3;extension++) {
                            assertEquals(section,seam(parts,arm,0,true,extension));
                        }
                    }
                }
            }
        });
    }

    @Test void decorativePiersHaveBroadShaftsAndCapsAboveThePlainIntermediates() {
        withAtlas(atlas -> {
            var library = new FurnitureMeshes(IndigoRenderer.INSTANCE, "/assets/oikos/railings/meshes.bin.gz", null);
            for (String style : List.of("modern","gothic")) {
                var parts = new RailingModel.Parts(library, style, atlas[0]);
                for (int base=-7;base<=0;base++) {
                    var post = parts.bake(new RailingBlock.Layout(0,0,base,true,true,true),null);
                    var bar = parts.bake(new RailingBlock.Layout(0,0,base,true,true,false),null);
                    var postBounds = bounds(post,base);
                    var barBounds = bounds(bar,base);
                    assertTrue(postBounds[0] >= 3 * barBounds[0]);
                    assertEquals(1,postBounds[1]);
                    assertTrue(barBounds[1] <= 60./64);
                }
            }
        });
    }

    private static double[] bounds(List<BakedQuad> quads, int base) {
        double shaft = 0, top = 0, bottom = 1;
        for (var q : quads) {
            double lo = 1, hi = 0;
            for (int i=0;i<4;i++) {
                double y = at(q,i,1) - base/8.;
                lo = Math.min(lo,y);
                hi = Math.max(hi,y);
            }
            if (lo <= .5 && hi >= .5)
                for (int i=0;i<4;i++) shaft = Math.max(shaft,Math.abs(at(q,i,0)-.5));
            bottom = Math.min(bottom,lo);
            top = Math.max(top,hi);
        }
        assertEquals(0,bottom);
        return new double[]{shaft,top};
    }

    // Compare the complete transverse section at each join. Keep signed
    // lateral coordinates in a common frame, including the two-to-one runs.
    private static TreeSet<Long> seam(RailingModel.Parts parts, int arm, int rise, boolean column) {
        return seam(parts,arm,rise,column,0);
    }

    private static TreeSet<Long> seam(RailingModel.Parts parts, int arm, int rise, boolean column, int extension) {
        int base = -(arm % 8);
        int bit = 1 << arm;
        long slope = (rise & 255L) << ((arm & 7) * 8);
        var layout = new RailingBlock.Layout(bit, arm < 8 ? slope : 0, base, true, true, true,
                0, 0, column ? bit : 0, arm >= 8 ? slope : 0, extension << (2*arm));
        int dx = RailingBlock.dx(arm), dz = RailingBlock.dz(arm);
        double length = Math.hypot(dx, dz);
        double end = column ? (13+extension)/16.0 : length * .5;
        var seam = new TreeSet<Long>();
        for (var q : parts.bake(layout, null)) for (int i = 0; i < 4; i++) {
            double x = at(q,i,0) - .5, z = at(q,i,2) - .5;
            double along = (dx * x + dz * z) / length;
            assertTrue(along <= end + .000001);
            if (along < end - .000001) continue;
            long y = Math.round((at(q,i,1) - base * .125 - rise * .0625) * 16384);
            long across = Math.round((dz*x - dx*z) / length * 16384) * ((arm & 2) != 0 ? -1 : 1);
            seam.add((y << 20) + across);
        }
        assertFalse(seam.isEmpty());
        return seam;
    }

    private static float at(BakedQuad quad, int vertex, int component) {
        return Float.intBitsToFloat(quad.getVertices()[vertex * 8 + component]);
    }
}

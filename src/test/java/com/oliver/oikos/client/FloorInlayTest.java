package com.oliver.oikos.client;

import net.minecraft.resources.ResourceLocation;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.WoodLayerBlock;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static com.oliver.oikos.client.BookshelfDoorPreviewTest.render;
import static com.oliver.oikos.client.BookshelfPreviewTest.bake;
import static com.oliver.oikos.client.BookshelfPreviewTest.withAtlas;
import static org.junit.jupiter.api.Assertions.*;

class FloorInlayTest {
    private static final BlockPos POS = new BlockPos(-13, 64, 5);
    private static final String FLOOR = "walnut_herringbone_georgian";
    private static final int TRIM = 36;

    private static BakedModel model(OikosClient.Models models, TextureAtlasSprite[] atlas, ModelResourceLocation id) {
        return models.wrap(bake("oak_polished_block", Direction.NORTH, atlas[0]), id, null, sprite -> {
            var path = sprite.texture().getPath();
            int tile = Integer.parseInt(path.substring(path.lastIndexOf('/')+1));
            return atlas[(path.startsWith("block/inlay/") ? TRIM : 0) + tile];
        });
    }

    private static BlockAndTintGetter view(Map<BlockPos, BlockState> wall) {
        return (BlockAndTintGetter) Proxy.newProxyInstance(FloorInlayTest.class.getClassLoader(),
                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> {
                    assertEquals("getBlockState", method.getName());
                    return wall.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
                });
    }

    @Test
    void futureDesignsCannotInheritTheCutoutOrThinVeneerTreatment() {
        withAtlas(atlas -> {
            assertEquals(108, Oikos.INLAID.size());
            Oikos.INLAID.forEach((path, surface) -> FloorInlay.requireLegacy(path, surface.trim()));
            assertThrows(IllegalArgumentException.class, () ->
                    FloorInlay.requireLegacy("oak_polished_new_block", "oak_new"));
            assertThrows(IllegalArgumentException.class, () ->
                    FloorInlay.requireLegacy("oak_polished_modern_block", "oak_new"));
            for (int depth : List.of(1, 2, 3, 8)) {
                float z = 4.125f / 64;
                assertEquals(com.oliver.oikos.PanellingBlock.recess(z, depth, false),
                        com.oliver.oikos.PanellingBlock.recess(z, depth, true));
            }
        });
    }

    // The texture's left and bottom edges in world coordinates. A ceiling
    // flips the floor vertically. The east and north walls face the other way.
    private static BlockPos[] ring(Direction face) {
        Direction left = switch (face) {
            case UP, DOWN, SOUTH -> Direction.WEST;
            case NORTH -> Direction.EAST;
            case WEST -> Direction.NORTH;
            case EAST -> Direction.SOUTH;
        };
        Direction bottom = switch (face) {
            case UP -> Direction.SOUTH;
            case DOWN -> Direction.NORTH;
            default -> Direction.DOWN;
        };
        var right = left.getOpposite();
        var top = bottom.getOpposite();
        return new BlockPos[]{POS.relative(left), POS.relative(left).relative(bottom),
                POS.relative(bottom), POS.relative(right).relative(bottom), POS.relative(right),
                POS.relative(right).relative(top), POS.relative(top), POS.relative(left).relative(top)};
    }

    @Test
    void plainAndInlaidNeighboursSelectTheSame47TilesWithoutChangingTheGrain() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var self = Oikos.INLAID.get(FLOOR + "_block").block().defaultBlockState();
            var plain = Oikos.PARQUET.get("walnut_herringbone_block").defaultBlockState();
            var model = model(models, atlas, BlockModelShaper.stateToModelLocation(self));
            int grain = Synapheia.repeatTileIndex(POS.getX(), POS.getY(), POS.getZ(), Direction.UP);
            var seen = new HashSet<Integer>();
            var map = new HashMap<BlockPos, BlockState>();
            var terrain = new SodiumTerrain(view(map), POS);
            var ring = ring(Direction.UP);
            for (int mask = 0; mask < 256; mask++) {
                int tile = Synapheia.connectedTileIndex(mask);
                seen.add(tile);
                for (var neighbour : new BlockState[]{plain, self}) {
                    map.clear();
                    map.put(POS, self);
                    for (int i = 0; i < 8; i++) if ((mask & (1 << i)) != 0) map.put(ring[i], neighbour);
                    terrain.render(() -> {
                        var top = model.getQuads(self, Direction.UP, null);
                        assertSame(atlas[grain], top.get(0).getSprite());
                        assertEquals(tile == 26 ? 1 : 2, top.size());
                        if (tile != 26) assertSame(atlas[TRIM+tile], top.get(1).getSprite());
                    });
                    int[] count = new int[1];
                    render(map, POS, model).forEach(q -> {
                        if (q.lightFace() != Direction.UP) return;
                        int index = q.material().blendMode() == BlendMode.CUTOUT_MIPPED ? TRIM+tile : grain;
                        assertEquals(atlas[index].getU(0), q.u(0));
                        assertEquals(Direction.UP, q.cullFace());
                        count[0]++;
                    });
                    assertEquals(tile == 26 ? 1 : 2, count[0]);
                }
            }
            assertEquals(47, seen.size());
            assertEquals(0, Synapheia.connectedTileIndex(170)); // diagonals alone
            assertEquals(13, Synapheia.connectedTileIndex(28)); // north-west outside corner
            assertEquals(26, Synapheia.connectedTileIndex(255));
            assertEquals(45, Synapheia.connectedTileIndex(127)); // missing north-west diagonal
            var centre = model(models, atlas, BlockModelShaper.stateToModelLocation(plain));
            terrain.render(() -> assertEquals(1, centre.getQuads(plain, Direction.UP, null).size()));
        });
    }

    @Test
    void undersideAndEachWallReadAll47TilesInTheirOwnPlane() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var floor = Oikos.INLAID.get(FLOOR + "_block");
            var self = floor.block().defaultBlockState();
            var plain = Oikos.PARQUET.get("walnut_herringbone_block").defaultBlockState();
            var model = model(models, atlas, BlockModelShaper.stateToModelLocation(self));
            var map = new HashMap<BlockPos, BlockState>();
            var seen = new HashSet<Integer>();
            for (int mask = 0; mask < 256; mask++) {
                int tile = Synapheia.connectedTileIndex(mask);
                if (!seen.add(tile)) continue;
                var ink = artwork(floor.trim(), tile);
                for (Direction face : Direction.values()) {
                    if (face == Direction.UP) continue;
                    var neighbours = ring(face);
                    for (var neighbour : List.of(self, plain)) {
                        map.clear();
                        map.put(POS, self);
                        for (int i = 0; i < 8; i++) if ((mask & (1 << i)) != 0) map.put(neighbours[i], neighbour);
                        assertFitted(model, atlas, self, map, face, tile, ink);
                    }
                }
            }
            assertEquals(47, seen.size());
        });
    }

    @Test
    void partialWallsAndUndersidesClipToTheOriginalGrainAndLeaveInternalRisersBare() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (String shape : List.of("layer", "stairs")) {
                var floor = Oikos.INLAID.get(FLOOR + "_" + shape);
                var ink = artwork(floor.trim(), 0);
                for (var state : floor.block().getStateDefinition().getPossibleStates()) {
                    var model = model(models, atlas, BlockModelShaper.stateToModelLocation(state));
                    assertFitted(model, atlas, state, Map.of(POS, state), null, 0, ink);
                }
            }
        });
    }

    private static BitSet artwork(String trim, int tile) {
        var path = "/assets/oikos/textures/block/inlay/" + trim + "/" + tile + ".png";
        try (var input = FloorInlayTest.class.getResourceAsStream(path);
             var image = NativeImage.read(input)) {
            var pixels = image.getPixelsRGBA();
            var ink = new BitSet(pixels.length);
            for (int i = 0; i < pixels.length; i++) if (pixels[i] >>> 24 == 255) ink.set(i);
            return ink;
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    // A stair tread and its neighbour can have the same projection but different
    // depth or cull buckets. Compare the partition with each original plane.
    private record Plane(Direction face, Direction cull, float depth) {
        static Plane of(Direction face, Direction cull, float x, float y, float z) {
            return new Plane(face, cull, switch (face.getAxis()) {
                case X -> x;
                case Y -> y;
                case Z -> z;
            });
        }
    }

    private static BitSet rectangle(float u, float v, float oppositeU, float oppositeV) {
        int x0 = Math.round(128*Math.min(u, oppositeU)), x1 = Math.round(128*Math.max(u, oppositeU));
        int y0 = Math.round(128*Math.min(v, oppositeV)), y1 = Math.round(128*Math.max(v, oppositeV));
        assertTrue(x1 > x0 && y1 > y0);
        var pixels = new BitSet(128*128);
        for (int y = y0; y < y1; y++) pixels.set(128*y+x0, 128*y+x1);
        return pixels;
    }

    private static void assertFitted(BakedModel model, TextureAtlasSprite[] atlas, BlockState state,
                                     Map<BlockPos, BlockState> world, Direction only, int tile, BitSet ink) {
        var remaining = new HashMap<Plane, BitSet>();
        for (var surface : PolishedGeometry.of(state)) {
            var face = surface.side();
            if (face == Direction.UP || only != null && face != only) continue;
            var a = surface.a();
            var c = surface.c();
            var plane = Plane.of(face, surface.cull(), a.x(), a.y(), a.z());
            remaining.computeIfAbsent(plane, key -> new BitSet()).or(rectangle(
                    Synapheia.u(face, a.x(), a.z()), Synapheia.v(face, a.y(), a.z()),
                    Synapheia.u(face, c.x(), c.z()), Synapheia.v(face, c.y(), c.z())));
        }
        var buckets = new HashMap<Direction, List<BakedQuad>>();
        Runnable read = () -> {
            for (int i = 0; i < 7; i++) {
                var bucket = i == 6 ? null : Direction.from3DDataValue(i);
                if (only != null && only != bucket) continue;
                var quads = model.getQuads(world == null ? null : state, bucket, null).stream()
                        .filter(q -> q.getDirection() != Direction.UP).toList();
                buckets.put(bucket, quads);
                for (var quad : quads) {
                    var side = quad.getDirection();
                    int grain = world == null ? 0 : Synapheia.repeatTileIndex(POS.getX(), POS.getY(), POS.getZ(), side);
                    boolean trim = quad.getSprite() == atlas[TRIM + tile];
                    if (!trim) assertSame(atlas[grain], quad.getSprite(), side::toString);
                    int[] data = quad.getVertices();
                    Plane plane = null;
                    float[] u = new float[4], v = new float[4];
                    for (int j = 0; j < 4; j++) {
                        int k = j*8;
                        float x = Float.intBitsToFloat(data[k]), y = Float.intBitsToFloat(data[k+1]);
                        float z = Float.intBitsToFloat(data[k+2]);
                        var here = Plane.of(side, bucket, x, y, z);
                        if (j == 0) plane = here;
                        else assertEquals(plane, here);
                        u[j] = Synapheia.u(side, x, z);
                        v[j] = Synapheia.v(side, y, z);
                        int normal = data[k+7];
                        assertEquals(side.getStepX()*127, (byte) normal);
                        assertEquals(side.getStepY()*127, (byte) (normal >>> 8));
                        assertEquals(side.getStepZ()*127, (byte) (normal >>> 16));
                        assertEquals(quad.getSprite().getU(u[j]), Float.intBitsToFloat(data[k+4]));
                        assertEquals(quad.getSprite().getV(v[j]), Float.intBitsToFloat(data[k+5]));
                    }
                    assertTrue((u[1]-u[0])*(v[2]-v[0]) < (u[2]-u[0])*(v[1]-v[0]), "Inward winding");
                    var left = remaining.get(plane);
                    assertNotNull(left, "Face moved off its substrate or into another cull bucket");
                    var area = rectangle(u[0], v[0], u[2], v[2]);
                    int before = left.cardinality();
                    left.andNot(area);
                    assertEquals(area.cardinality(), before-left.cardinality(), "Overlapping or overhanging wood");
                    if (side.getAxis().isHorizontal() && bucket == null) assertFalse(trim, "Internal riser");
                    else if (trim) {
                        area.andNot(ink);
                        assertTrue(area.isEmpty(), "Transparent texel on a solid border");
                    } else assertFalse(area.intersects(ink), "Untrimmed wood inside the border");
                }
            }
        };
        if (world == null) read.run();
        else new SodiumTerrain(view(world), POS).render(read);
        remaining.forEach((plane, left) -> assertTrue(left.isEmpty(), plane::toString));
        if (world == null) return;
        var indices = new HashMap<Direction, Integer>();
        render(world, POS, model).forEach(q -> {
            if (q.lightFace() == Direction.UP || only != null && only != q.lightFace()) return;
            assertEquals(BlendMode.SOLID, q.material().blendMode());
            var bucket = q.cullFace();
            var baked = buckets.get(bucket).get(indices.merge(bucket, 1, Integer::sum) - 1);
            assertEquals(baked.getDirection(), q.lightFace());
            assertArrayEquals(baked.getVertices(), q.toBakedQuad(baked.getSprite()).getVertices());
        });
        buckets.forEach((bucket, quads) -> assertEquals(quads.size(), indices.getOrDefault(bucket, 0)));
    }

    @Test
    void compatibleFloorsCanChangePatternWithoutAddingAnInsideBorder() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var self = Oikos.INLAID.get(FLOOR + "_block").block().defaultBlockState();
            var model = model(models, atlas, BlockModelShaper.stateToModelLocation(self));
            var layer = Oikos.PARQUET.get("walnut_herringbone_layer").defaultBlockState();
            var map = new HashMap<BlockPos, BlockState>();
            map.put(POS, self);
            var terrain = new SodiumTerrain(view(map), POS);
            terrain.render(() -> {
                for (var neighbour : new BlockState[]{layer, Oikos.PARQUET.get("oak_herringbone_block").defaultBlockState(),
                        Oikos.INLAID.get("walnut_herringbone_gothic_block").block().defaultBlockState()}) {
                    map.put(POS.east(), neighbour);
                    assertSame(atlas[TRIM], model.getQuads(self, Direction.UP, null).get(1).getSprite());
                }
                for (var neighbour : new BlockState[]{layer.setValue(WoodLayerBlock.TOP, true),
                        layer.setValue(WoodLayerBlock.LAYERS, 8),
                        Oikos.PARQUET.get("walnut_floorboards_block").defaultBlockState(),
                        Oikos.PARQUET.get("basketweave_block").defaultBlockState(),
                        Oikos.POLISHED.get("walnut_polished_block").defaultBlockState(),
                        Oikos.INLAID.get("walnut_polished_georgian_block").block().defaultBlockState()}) {
                    map.put(POS.east(), neighbour);
                    assertSame(atlas[TRIM+1], model.getQuads(self, Direction.UP, null).get(1).getSprite());
                }
            });
        });
    }

    @Test
    void onlyPolishedBordersFollowAnUnambiguousMatchingHerringboneField() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var base = bake("oak_polished_block", Direction.NORTH, atlas[0]);
            for (var wood : Oikos.WOODS) for (var style : List.of("modern", "georgian", "gothic")) {
                var plain = Oikos.PARQUET.get(wood + "_herringbone_block").defaultBlockState();
                var other = Oikos.PARQUET.get(Oikos.inlayWood(wood) + "_herringbone_block").defaultBlockState();
                for (String shape : List.of("block","layer","stairs")) {
                    var border = Oikos.INLAID.get(wood + "_polished_" + style + "_" + shape).block().defaultBlockState();
                    if (shape.equals("layer")) border = border.setValue(WoodLayerBlock.LAYERS,8);
                    var model = models.wrap(base, BlockModelShaper.stateToModelLocation(border), null, id -> {
                        String path = id.texture().getPath();
                        int tile = Integer.parseInt(path.substring(path.lastIndexOf('/')+1));
                        return atlas[(path.contains("herringbone") ? 96 : path.startsWith("block/inlay/") ? TRIM : 0)+tile];
                    });
                    var map = new HashMap<BlockPos,BlockState>();
                    map.put(POS,border);
                    map.put(POS.east(),plain);
                    checkTreads(atlas,model,map,96);
                    map.put(POS.west(),Oikos.PARQUET.get(wood + "_floorboards_block").defaultBlockState());
                    checkTreads(atlas,model,map,0);
                    map.remove(POS.west());
                    map.put(POS.east(),other);
                    checkTreads(atlas,model,map,0);
                    map.remove(POS.east());
                    map.put(POS.east().north(),plain);
                    checkTreads(atlas,model,map,0);
                }
            }
        });
    }

    private static void checkTreads(TextureAtlasSprite[] atlas, BakedModel model, Map<BlockPos,BlockState> map, int offset) {
        var state = map.get(POS);
        var top = atlas[offset + Synapheia.repeatTileIndex(POS.getX(),POS.getY(),POS.getZ(),Direction.UP)];
        int[] hits = {0};
        new SodiumTerrain(view(map),POS).render(() -> {
            for (Direction side : new Direction[]{Direction.UP,null}) {
                for (var q : model.getQuads(state,side,null)) {
                    if (q.getDirection() != Direction.UP) continue;
                    if (java.util.Arrays.asList(atlas).subList(TRIM, TRIM + FloorInlay.TILES).contains(q.getSprite())) continue;
                    assertSame(top,q.getSprite());
                    hits[0]++;
                }
            }
        });
        assertEquals(state.getBlock() instanceof StairBlock ? 2 : 1,hits[0]);
        render(map,POS,model).forEach(q -> {
            if (q.lightFace() != Direction.UP || q.material().blendMode() == BlendMode.CUTOUT_MIPPED) return;
            assertEquals(top.getU(q.x(0)),q.u(0));
            hits[0]--;
        });
        assertEquals(0,hits[0]);
    }

    @Test
    void fullLandingAndEveryStairTurnUseOneContinuousBorderOnBothRenderers() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var landing = Oikos.INLAID.get("oak_polished_gothic_block").block().defaultBlockState();
            var stairs = Oikos.INLAID.get("oak_polished_gothic_stairs").block().defaultBlockState();
            var map = new HashMap<BlockPos, BlockState>();
            // The seam crosses a chunk boundary. Both ends of the stair side
            // must keep the scale of the landing even if just one end rises.
            var start = new BlockPos(-1,66,-1);
            map.put(start, landing);
            for (var facing : Direction.Plane.HORIZONTAL) for (var turn : StairsShape.values()) {
                var step = stairs.setValue(StairBlock.FACING,facing).setValue(StairBlock.SHAPE,turn);
                map.put(start.east(),step);
                assertOverlay(models,atlas,map,start,1);
                assertOverlay(models,atlas,map,start.east(),3);
            }
            // A thin, top-hung layer does not fill the riser at the low end.
            map.put(start.east(),stairs.setValue(StairBlock.FACING,Direction.EAST));
            var lip = Oikos.INLAID.get("oak_polished_gothic_layer").block().defaultBlockState()
                    .setValue(WoodLayerBlock.TOP,true);
            map.put(start,lip);
            assertOverlay(models,atlas,map,start,0);
            assertOverlay(models,atlas,map,start.east(),0);
            map.put(start,lip.setValue(WoodLayerBlock.LAYERS,8));
            assertOverlay(models,atlas,map,start,1);
            assertOverlay(models,atlas,map,start.east(),3);
        });
    }

    private static void assertOverlay(OikosClient.Models models, TextureAtlasSprite[] atlas,
                                      Map<BlockPos, BlockState> map, BlockPos pos, int tile) {
        var state = map.get(pos);
        var model = model(models,atlas,BlockModelShaper.stateToModelLocation(state));
        var sprite = atlas[TRIM+tile];
        var terrain = new SodiumTerrain(view(map),pos);
        int[] count = {0};
        terrain.render(() -> {
            for (Direction side : new Direction[]{Direction.UP, null}) {
                for (var quad : model.getQuads(state,side,null)) {
                    if (quad.getDirection() != Direction.UP) continue;
                    var data = quad.getVertices();
                    if (java.util.Arrays.asList(atlas).subList(0, TRIM).contains(quad.getSprite())) continue;
                    assertSame(sprite,quad.getSprite());
                    for (int i = 0; i < 32; i += 8) {
                        assertEquals(sprite.getU(Float.intBitsToFloat(data[i])),Float.intBitsToFloat(data[i+4]));
                        assertEquals(sprite.getV(Float.intBitsToFloat(data[i+2])),Float.intBitsToFloat(data[i+5]));
                    }
                    count[0]++;
                }
            }
        });
        assertTrue(count[0] >= 1 && count[0] <= 3);
        render(map,pos,model).forEach(q -> {
            if (q.lightFace() != Direction.UP || q.material().blendMode() != BlendMode.CUTOUT_MIPPED) return;
            for (int i = 0; i < 4; i++) {
                assertEquals(sprite.getU(q.x(i)),q.u(i));
                assertEquals(sprite.getV(q.z(i)),q.v(i));
            }
            count[0]--;
        });
        assertEquals(0,count[0]);
    }

    @Test
    void everyInventoryShapeAndEveryTreadGetsTheCorrectBorderHeight() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var masks = new HashMap<String, BitSet>();
            Oikos.INLAID.forEach((id, floor) -> {
                var icon = model(models, atlas, new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath("oikos", id), "inventory"));
                assertTrue(((net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel) icon).isVanillaAdapter());
                assertTrue(hasTrim(icon, atlas, null));
                var shape = floor.block().defaultBlockState();
                if (shape.getBlock() instanceof StairBlock) shape = shape.setValue(StairBlock.FACING, Direction.SOUTH);
                assertFitted(icon, atlas, shape, null, null, 0,
                        masks.computeIfAbsent(floor.trim(), trim -> artwork(trim, 0)));
                for (var state : floor.block().getStateDefinition().getPossibleStates()) {
                    var model = model(models, atlas, BlockModelShaper.stateToModelLocation(state));
                    assertTrue(SodiumTerrain.furniture(model));
                    assertTrue(hasTrim(model, atlas, state));
                }
            });
        });
    }

    private static boolean hasTrim(BakedModel model, TextureAtlasSprite[] atlas, BlockState state) {
        var at = new HashSet<Float>();
        var trim = new HashSet<Float>();
        for (Direction side : new Direction[]{Direction.UP, null}) {
            for (BakedQuad q : model.getQuads(state, side, null)) {
                if (q.getDirection() != Direction.UP) continue;
                float y = Float.intBitsToFloat(q.getVertices()[1]);
                if (q.getSprite() == atlas[0]) at.add(y);
                else {
                    // Compare projected tread heights. The old cutout is allowed
                    // within two Sodium position steps, never required to move.
                    float tread = Math.round(y * 8) / 8f;
                    assertEquals(tread, y, 1/1024f);
                    trim.add(tread);
                    assertSame(atlas[TRIM], q.getSprite());
                    int[] data = q.getVertices();
                    for (int i = 0; i < 32; i += 8) {
                        assertEquals(atlas[TRIM].getU(Float.intBitsToFloat(data[i])),
                                Float.intBitsToFloat(data[i+4]), "Tread U must use the whole block");
                        assertEquals(atlas[TRIM].getV(Float.intBitsToFloat(data[i+2])),
                                Float.intBitsToFloat(data[i+5]), "Tread V must use the whole block");
                    }
                }
            }
        }
        assertEquals(at, trim);
        return !trim.isEmpty();
    }
}

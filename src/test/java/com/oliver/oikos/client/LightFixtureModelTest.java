package com.oliver.oikos.client;

import com.oliver.oikos.BedsideBlock;
import com.oliver.oikos.CeilingLightBlock;
import com.oliver.oikos.CofferedCeilingBlock;
import com.oliver.oikos.DressingTableBlock;
import com.oliver.oikos.LightFixture;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.PanellingBlock;
import com.oliver.oikos.PictureLightBlock;
import com.oliver.oikos.SilkColour;
import com.oliver.oikos.WoodLayerBlock;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.BlockAndTintGetter;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.DoubleSummaryStatistics;
import java.util.Map;
import java.util.HashSet;

import static com.oliver.oikos.client.BookshelfDoorPreviewTest.render;
import static com.oliver.oikos.client.BookshelfPreviewTest.*;
import static org.junit.jupiter.api.Assertions.*;

class LightFixtureModelTest {
    private static final BlockPos POS = new BlockPos(0, 62, 0);

    private static LightFixtureModel wrap(OikosClient.Models models, BakedModel base, ModelResourceLocation id, TextureAtlasSprite[] atlas) {
        return assertInstanceOf(LightFixtureModel.class, models.wrap(base, id, null, texture -> {
            var path = texture.texture().getPath();
            if (path.startsWith("block/silk/")) return atlas[3];
            assertTrue(path.startsWith("block/lights/"));
            if (path.endsWith("_lit") || path.contains("/flame") || path.contains("/heart")) return atlas[1];
            if (path.endsWith("/wick")) return atlas[2];
            return atlas[0];
        }));
    }

    @Test
    void onlyTheWorkingEndOfEachLightEmitsAndOnlyWhileLit() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var block : Oikos.LIGHTS) {
                var fixture = block.fixture();
                if (fixture == LightFixture.GEORGIAN_PICTURE) continue;
                var base = bake(fixture.id, Direction.NORTH, atlas[0]);
                var item = wrap(models, base, new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath("oikos", fixture.id), "inventory"), atlas);
                assertTrue(item.isVanillaAdapter());
                var icon = item.getQuads(null, null, null);
                assertSame(icon, item.getQuads(null, null, null));
                assertTrue(!icon.isEmpty() && icon.size() < 1200, fixture.id);
                for (var q : icon) for (int i = 0; i < 4; i++) for (int j = 0; j < 3; j++) {
                    float c = Float.intBitsToFloat(q.getVertices()[i*8 + j]);
                    assertTrue(c > 0 && c < 1, fixture.id);
                }
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    var model = wrap(models, base, BlockModelShaper.stateToModelLocation(state), atlas);
                    assertTrue(SodiumTerrain.furniture(model));
                    var quads = model.getQuads(state, null, null);
                    assertFalse(quads.isEmpty());
                    assertSame(quads, model.getQuads(state, null, null));
                    boolean end = !fixture.pendant() || switch (state.getValue(CeilingLightBlock.PART)) {
                        case SINGLE, BOTTOM -> true;
                        case TOP, ROD -> false;
                    };
                    boolean lit = end && state.getValue(PictureLightBlock.LIT);
                    boolean candles = fixture.flames != null && end;
                    assertEquals(candles, quads.stream().anyMatch(q -> q.getSprite() == atlas[2]));
                    assertEquals(lit, quads.stream().anyMatch(q -> q.getSprite() == atlas[1]
                            || q.getSprite() == atlas[3] && !q.isShade()));
                    int[] count = {0};
                    render(Map.of(POS, state), POS, model).forEach(q -> {
                        if (q.material().blendMode() == BlendMode.CUTOUT) {
                            assertTrue(lit && candles && q.material().emissive());
                        } else assertEquals(BlendMode.SOLID, q.material().blendMode());
                        assertEquals(1, q.faceNormal().length(), .015);
                        var sprite = quads.get(count[0]++).getSprite();
                        assertEquals(sprite == atlas[1] || lit && sprite == atlas[3], q.material().emissive());
                        if (q.material().emissive()) assertEquals(0xf000f0, q.lightmap(0));
                    });
                    assertEquals(quads.size(), count[0]);
                }
            }
        });
    }

    @Test
    void spotlightsKeepTheirTwoCentimetreRimAndFollowTheFinishedCeilingInBothRenderers() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var board = Oikos.POLISHED.get("oak_polished_layer").defaultBlockState().setValue(WoodLayerBlock.TOP, true);
            var coffer = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("erydon",
                    "ceiling_coffered_byzantine_mesh_test")).defaultBlockState();
            var ceilings = Map.of(board.setValue(WoodLayerBlock.LAYERS, 1), 7d / 8,
                    board.setValue(WoodLayerBlock.LAYERS, 8), 0d, coffer, 14.57972 / 16);
            var spots = Oikos.LIGHTS.stream().filter(b -> b.fixture().spotlight()).toList();
            assertEquals(4, spots.size());
            for (var block : spots) {
                var base = bake(block.fixture().id, Direction.NORTH, atlas[0]);
                assertEquals(2, block.getStateDefinition().getPossibleStates().size());
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    var model = wrap(models, base, BlockModelShaper.stateToModelLocation(state), atlas);
                    int faces = model.getQuads(state, null, null).size();
                    assertTrue(faces > 0 && faces <= 48, state::toString);
                    for (var entry : ceilings.entrySet()) {
                        var support = entry.getKey();
                        double seat = 1 + entry.getValue();
                        var cells = Map.of(POS, state, POS.above(), support);
                        var world = (BlockAndTintGetter) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) ->
                                        cells.getOrDefault(args[0], Blocks.AIR.defaultBlockState()));
                        var sodium = new ArrayList<BakedQuad>();
                        new SodiumTerrain(world, POS).render(() -> sodium.addAll(model.getQuads(state, null, null)));
                        assertEquals(faces + (support == coffer ? 17 : 0), sodium.size());
                        var rim = new DoubleSummaryStatistics();
                        var body = new DoubleSummaryStatistics();
                        var sleeve = new DoubleSummaryStatistics();
                        int[] count = {0, 0};
                        render(cells, POS, model).forEach(q -> {
                            int index = count[0]++;
                            var baked = sodium.get(index);
                            assertEquals(baked.getSprite() == atlas[1], q.material().emissive());
                            if (q.material().emissive()) count[1]++;
                            for (int i = 0; i < 4; i++) {
                                var data = baked.getVertices();
                                assertEquals(q.x(i), Float.intBitsToFloat(data[8*i]));
                                assertEquals(q.y(i), Float.intBitsToFloat(data[8*i+1]));
                                assertEquals(q.z(i), Float.intBitsToFloat(data[8*i+2]));
                                double radius = Math.hypot(q.x(i) - .5, q.z(i) - .5);
                                if (index < faces) {
                                    body.accept(q.y(i));
                                    if (Math.abs(q.y(i) - (seat - .01)) < .0001) rim.accept(radius);
                                } else {
                                    sleeve.accept(q.y(i));
                                    assertEquals(3.5 / 64, radius, .0001);
                                }
                                if (q.material().emissive()) {
                                    assertTrue(radius < .04);
                                    assertEquals(seat - .5 / 64, q.y(i), .0001);
                                }
                            }
                        });
                        assertEquals(sodium.size(), count[0]);
                        assertEquals(state.getValue(PictureLightBlock.LIT), count[1] > 0);
                        assertEquals(.12, 2 * rim.getMax(), .0001);
                        assertEquals(.02, rim.getMax() - rim.getMin(), .0001);
                        assertEquals(seat, body.getMax(), .0001);
                        assertEquals(seat - .01, body.getMin(), .0001);
                        if (support == coffer) {
                            assertEquals(seat, sleeve.getMin(), .0001);
                            assertEquals(1 + 15d / 16, sleeve.getMax(), .0001);
                        }
                    }
                }
            }
        });
    }

    @Test
    void flushItemsShowTheDiffuserFromBelowOnlyInTheInventory() throws Exception {
        for (var fixture : LightFixture.values()) {
            if (fixture.mount != LightFixture.Mount.CEILING || fixture.pendant()) continue;
            String path = "/assets/oikos/models/item/" + fixture.id + ".json";
            try (var file = new InputStreamReader(getClass().getResourceAsStream(path), StandardCharsets.UTF_8)) {
                var view = BlockModel.fromStream(file).getTransforms();
                assertTrue(view.gui.rotation.x < -30 && view.gui.rotation.x > -60);
                assertTrue(view.gui.scale.x >= .95 && view.gui.scale.x <= 1.05);
                assertSame(ItemTransform.NO_TRANSFORM, view.firstPersonRightHand);
                assertSame(ItemTransform.NO_TRANSFORM, view.thirdPersonRightHand);
                assertSame(ItemTransform.NO_TRANSFORM, view.ground);
            }
        }
    }

    @Test
    void deskLampDiagonalsRotateEachFittingAndItsLightAroundTheFoot() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var block : Oikos.LIGHTS) {
                if (!block.fixture().deskLamp()) continue;
                var base = bake(block.fixture().id, Direction.NORTH, atlas[0]);
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    if (!PictureLightBlock.diagonal(state)) continue;
                    var cardinal = state.setValue(PictureLightBlock.DIAGONAL, false);
                    var original = wrap(models, base, BlockModelShaper.stateToModelLocation(cardinal), atlas).getQuads(cardinal, null, null);
                    var model = wrap(models, base, BlockModelShaper.stateToModelLocation(state), atlas);
                    var outline = state.getShape(EmptyBlockGetter.INSTANCE, POS).bounds().inflate(1.5/64);
                    int[] count = {0};
                    render(Map.of(POS, state), POS, model).forEach(q -> {
                        var data = original.get(count[0]++).getVertices();
                        for (int i = 0; i < 4; i++) {
                            double x = Float.intBitsToFloat(data[i*8]) - .5, z = Float.intBitsToFloat(data[i*8+2]) - .5;
                            assertEquals(.5 + (x-z)*Math.sqrt(.5), q.x(i), 1e-6);
                            assertEquals(.5 + (x+z)*Math.sqrt(.5), q.z(i), 1e-6);
                            assertEquals(Float.intBitsToFloat(data[i*8+1]), q.y(i));
                            assertTrue(outline.contains(q.x(i), q.y(i), q.z(i)), state::toString);
                        }
                        assertEquals(q.faceNormal().x(), q.normalX(0), .024);
                        assertEquals(q.faceNormal().z(), q.normalZ(0), .024);
                    });
                    assertEquals(original.size(), count[0]);
                }
            }
        });
    }

    @Test
    void allLargeFittingsHaveTheExpectedSpanAndNoStrayMeshVertices() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var block : Oikos.LIGHTS) {
                var fixture = block.fixture();
                var base = bake(fixture.id, Direction.NORTH, atlas[0]);
                if (fixture.spotlight()) continue;
                double small = 0;
                var property = PictureLightBlock.sizeProperty(fixture);
                for (var size : property.getPossibleValues()) {
                    var state = block.defaultBlockState().setValue(property, size);
                    var model = models.wrap(base, BlockModelShaper.stateToModelLocation(state), null, texture -> atlas[0]);
                    var world = (BlockAndTintGetter) Proxy.newProxyInstance(getClass().getClassLoader(),
                            new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> Blocks.AIR.defaultBlockState());
                    var bounds = state.getShape(world, POS).bounds().inflate(1.5 / 64);
                    double[] width = {0};
                    render(Map.of(POS, state), POS, model).forEach(q -> {
                        for (int i = 0; i < 4; ++i) {
                            double x = q.x(i), y = q.y(i), z = q.z(i);
                            assertTrue(bounds.contains(x, y, z), () -> state + " " + bounds + " " + x + " " + y + " " + z);
                            width[0] = Math.max(width[0], Math.abs(x - .5));
                        }
                    });
                    if (size == PictureLightBlock.Size.SMALL) small = width[0];
                    else if (fixture == LightFixture.MODERN_PENDANT) {
                        assertEquals(small, width[0]); // two full-length rails
                    } else assertTrue(width[0] >= 1.9 * small, state::toString);
                }
            }
        });
    }

    @Test
    void eachCandleFrameRevealsOneDistinctTipOnTheSameWick() throws Exception {
        String path = "/assets/oikos/textures/block/lights/flame";
        for (String suffix : new String[]{"", "1", "2", "3"}) {
            var image = javax.imageio.ImageIO.read(getClass().getResource(path + suffix + ".png"));
            assertEquals(48, image.getHeight());
            for (int frame = 0; frame < 3; ++frame) for (int slot = 0; slot < 4; ++slot) {
                int colour = image.getRGB(4 + (slot & 1) * 8, frame * 16 + 4 + (slot >> 1) * 8);
                assertEquals(slot == frame || slot == 3 ? 255 : 0, colour >>> 24);
            }
        }
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var block = Oikos.LIGHTS.stream().filter(b -> b.fixture() == LightFixture.GOTHIC_DESK)
                    .findFirst().orElseThrow();
            var state = block.defaultBlockState();
            var base = bake(block.fixture().id, Direction.NORTH, atlas[0]);
            var model = models.wrap(base, BlockModelShaper.stateToModelLocation(state), null, texture ->
                    texture.texture().getPath().contains("/flame") ? atlas[1] : atlas[0]);
            float[] heights = new float[3];
            int[] faces = new int[3];
            render(Map.of(POS, state), POS, model).forEach(q -> {
                if ((int) (q.u(0) * SLOTS) != 1) return;
                assertEquals(BlendMode.CUTOUT, q.material().blendMode());
                int pose = (int) ((q.u(0) * SLOTS - 1) * 2) + 2 * (int) (q.v(0) * 2);
                faces[pose]++;
                for (int i = 0; i < 4; i++) heights[pose] = Math.max(heights[pose], q.y(i));
            });
            assertArrayEquals(new int[]{14, 14, 14}, faces);
            assertTrue(heights[0] > heights[2] && heights[2] > heights[1]);
        });
    }

    @Test
    void sixteenWicksOccupyDistinctStationsAndUseStaggeredAtlasFrames() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var block = Oikos.LIGHTS.stream().filter(b -> b.fixture() == LightFixture.GOTHIC_PENDANT)
                    .findFirst().orElseThrow();
            var base = bake(block.fixture().id, Direction.NORTH, atlas[0]);
            var state = block.defaultBlockState().setValue(PictureLightBlock.SIZE, PictureLightBlock.Size.LARGE);
            var model = wrap(models, base, BlockModelShaper.stateToModelLocation(state), atlas);
            var sectors = new HashSet<Integer>();
            var phases = new HashSet<Integer>();
            for (int x = 0; x < 16; ++x) {
                var pos = POS.offset(x, 0, 0);
                int[] first = {-1};
                render(Map.of(pos, state), pos, model).forEach(q -> {
                    if (!q.material().emissive()) return;
                    if (first[0] == -1) first[0] = q.tag();
                    double angle = Math.atan2(q.x(0) - .5, q.z(0) - .5);
                    sectors.add((int) Math.floor(angle * 8 / Math.PI));
                });
                phases.add(first[0]);
            }
            assertEquals(16, sectors.size());
            assertEquals(4, phases.size());
        });
    }

    @Test
    void silkChangesOnlyTheClothAtEverySizeProfileAndSwitchState() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var block : Oikos.LIGHTS) {
                var fixture = block.fixture();
                if (!fixture.tableLamp()) continue;
                var base = bake(fixture.id, Direction.NORTH, atlas[0]);
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    var model = models.wrap(base, BlockModelShaper.stateToModelLocation(state), null, texture -> {
                        String path = texture.texture().getPath();
                        for (var dye : SilkColour.values()) {
                            if (path.equals("block/" + dye.path(false))) return atlas[1 + 2 * dye.ordinal()];
                            if (path.equals("block/" + dye.path(true))) return atlas[2 + 2 * dye.ordinal()];
                        }
                        return atlas[0];
                    });
                    var quads = model.getQuads(state, null, null);
                    var colour = state.getValue(PictureLightBlock.silkProperty(fixture));
                    var selected = atlas[1 + 2 * colour.ordinal()];
                    var edge = atlas[2 + 2 * colour.ordinal()];
                    assertTrue(quads.stream().anyMatch(q -> q.getSprite() == selected), state::toString);
                    assertEquals(fixture == LightFixture.MODERN_TABLE, quads.stream().anyMatch(q -> q.getSprite() == edge));
                    assertTrue(quads.stream().anyMatch(q -> q.getSprite() == atlas[0]));
                    assertTrue(quads.stream().allMatch(q -> q.getSprite() == selected || q.getSprite() == edge
                            || q.getSprite() == atlas[0]), state::toString);
                }
            }
        });
    }

    @Test
    void bothModernShadesSitOnTheSamePolishedBronzeCubeAtEachSize() {
        withAtlas(atlas -> {
            var block = Oikos.LIGHTS.stream().filter(b -> b.fixture() == LightFixture.MODERN_TABLE)
                    .findFirst().orElseThrow();
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var base = bake(block.fixture().id, Direction.NORTH, atlas[0]);
            for (var state : block.getStateDefinition().getPossibleStates()) {
                var model = models.wrap(base, BlockModelShaper.stateToModelLocation(state), null, texture -> {
                    var path = texture.texture().getPath();
                    if (path.equals("block/lights/bronze")) return atlas[1];
                    if (path.startsWith("block/silk/") && !path.endsWith("_border")) return atlas[2];
                    return atlas[0];
                });
                var quads = model.getQuads(state, null, null);
                boolean round = state.getValue(PictureLightBlock.SHADE) == PictureLightBlock.Shade.ROUND;
                assertEquals(round ? 40 : 4, quads.stream().filter(q -> q.getSprite() == atlas[2]).count());
                float width = PictureLightBlock.large(state) ? 24 : 16;
                float[] min = {1, 1, 1}, max = {0, 0, 0};
                for (var quad : quads) {
                    if (quad.getSprite() != atlas[1]) continue;
                    for (int i = 0; i < 4; i++) {
                        if (Float.intBitsToFloat(quad.getVertices()[i*8 + 1]) > (width + .4) / 64) continue;
                        for (int axis = 0; axis < 3; axis++) {
                            float v = Float.intBitsToFloat(quad.getVertices()[i*8 + axis]);
                            min[axis] = Math.min(min[axis], v);
                            max[axis] = Math.max(max[axis], v);
                        }
                    }
                }
                for (int axis = 0; axis < 3; axis++) assertEquals(width / 64f, max[axis] - min[axis], .001f);
            }
        });
    }

    @Test
    void extensionsMeetAtTheBlockEdgesAndKeepTheApprovedSuspensionWidth() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var block : Oikos.LIGHTS) {
                if (!block.fixture().pendant()) continue;
                var base = bake(block.fixture().id, Direction.NORTH, atlas[0]);
                for (var front : Direction.Plane.HORIZONTAL) {
                    var rod = block.defaultBlockState().setValue(CeilingLightBlock.PART, CeilingLightBlock.Part.ROD)
                            .setValue(PictureLightBlock.FACING, front);
                    var model = wrap(models, base, BlockModelShaper.stateToModelLocation(rod), atlas);
                    double[] span = {1, -1, 1, -1};
                    boolean twin = block.fixture() == LightFixture.MODERN_PENDANT;
                    render(Map.of(POS, rod), POS, model).forEach(q -> {
                        for (int i = 0; i < 4; i++) {
                            double across = (q.x(i)-.5)*front.getStepZ() - (q.z(i)-.5)*front.getStepX();
                            assertEquals(twin ? .5 : 0, Math.abs(across), 1.6/64);
                            span[0] = Math.min(span[0], q.y(i));
                            span[1] = Math.max(span[1], q.y(i));
                            span[2] = Math.min(span[2], across);
                            span[3] = Math.max(span[3], across);
                        }
                    });
                    assertTrue(span[2] < 0 && span[3] > 0);
                    if (twin) {
                        assertEquals(0, span[0]);
                        assertEquals(1, span[1]);
                    } else {
                        // End links must overlap the next run or they float apart.
                        assertTrue(span[0] < 0 && span[1] > 1);
                    }
                }
            }
        });
    }

    @Test
    void ceilingRosesReachTheCofferDeckAndStayInsideTheCarvingOnBothRenderers() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var coffer = Oikos.COFFERS.get(0).defaultBlockState();
            for (var block : Oikos.LIGHTS) {
                var fixture = block.fixture();
                if (fixture.mount != LightFixture.Mount.CEILING) continue;
                var base = bake(fixture.id, Direction.NORTH, atlas[0]);
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    boolean attached = !fixture.pendant() ? !PictureLightBlock.large(state) : switch (state.getValue(CeilingLightBlock.PART)) {
                        case SINGLE, TOP -> true;
                        case ROD, BOTTOM -> false;
                    };
                    var model = wrap(models, base, BlockModelShaper.stateToModelLocation(state), atlas);
                    var flat = model.getQuads(state, null, null);
                    var cells = Map.of(POS, state, POS.above(), coffer);
                    var world = (BlockAndTintGetter) Proxy.newProxyInstance(getClass().getClassLoader(),
                            new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> cells.getOrDefault(args[0], Blocks.AIR.defaultBlockState()));
                    var sodium = new ArrayList<BakedQuad>();
                    new SodiumTerrain(world, POS).render(() -> sodium.addAll(model.getQuads(state, null, null)));
                    int[] index = {0};
                    float[] highest = {0};
                    render(cells, POS, model).forEach(q -> {
                        int n = index[0]++;
                        var baked = sodium.get(n);
                        if (!attached && fixture.flames == null) assertSame(flat.get(n), baked);
                        for (int i = 0; i < 4; i++) {
                            float y = q.y(i);
                            assertEquals(y, Float.intBitsToFloat(baked.getVertices()[8*i + 1]));
                            if (!fixture.pendant()) {
                                assertEquals(Float.intBitsToFloat(flat.get(n).getVertices()[8*i + 1]) + (attached ? 3/16f : 0), y, .00001);
                            }
                            if (attached && y > 1) {
                                assertTrue(Math.abs(q.x(i) - .5) <= 4.75/16, state::toString);
                                assertTrue(Math.abs(q.z(i) - .5) <= 4.75/16, state::toString);
                            }
                            highest[0] = Math.max(highest[0], y);
                        }
                    });
                    assertEquals(sodium.size(), index[0]);
                    if (attached) assertEquals(1 + 3/16f, highest[0], 1e-5, state::toString);
                    assertSame(flat, model.getQuads(state, null, null), "flat mount cache must stay separate");
                }
            }
        });
    }

    @Test
    void thinnerCoffersKeepEveryRoseSeatedAndThePendantBowlAtItsOriginalHeight() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var full = Oikos.COFFERS.get(0).defaultBlockState();
            for (var block : Oikos.LIGHTS) {
                var fixture = block.fixture();
                if (fixture.mount != LightFixture.Mount.CEILING) continue;
                var base = bake(fixture.id, Direction.NORTH, atlas[0]);
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    if (!state.getValue(PictureLightBlock.LIT) || PictureLightBlock.facing(state) != Direction.NORTH) continue;
                    if (fixture.pendant() && switch (state.getValue(CeilingLightBlock.PART)) {
                        case ROD, BOTTOM -> true;
                        default -> false;
                    }) continue;
                    var model = wrap(models, base, BlockModelShaper.stateToModelLocation(state), atlas);
                    boolean bridge = !fixture.pendant() && PictureLightBlock.large(state);
                    var flat = new DoubleSummaryStatistics();
                    render(Map.of(POS, state), POS, model).forEach(q -> {
                        for (int i = 0; i < 4; i++) flat.accept(q.y(i));
                    });
                    for (int n = 1; n < 8; n++) {
                        double seat = bridge ? CofferedCeilingBlock.rim(n) : CofferedCeilingBlock.deck(n);
                        var cells = Map.of(POS, state, POS.above(), full.setValue(CofferedCeilingBlock.LAYERS, n));
                        var world = (BlockAndTintGetter) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) ->
                                        cells.getOrDefault(args[0], Blocks.AIR.defaultBlockState()));
                        var sodium = new ArrayList<BakedQuad>();
                        new SodiumTerrain(world, POS).render(() -> sodium.addAll(model.getQuads(state, null, null)));
                        var heights = new DoubleSummaryStatistics();
                        int[] index = {0};
                        render(cells, POS, model).forEach(q -> {
                            var data = sodium.get(index[0]++).getVertices();
                            for (int i = 0; i < 4; i++) {
                                assertEquals(q.y(i), Float.intBitsToFloat(data[i * 8 + 1]));
                                heights.accept(q.y(i));
                            }
                        });
                        assertEquals(sodium.size(), index[0]);
                        assertEquals(1 + seat, heights.getMax(), 1e-5, state::toString);
                        assertEquals(flat.getMin() + (fixture.pendant() ? 0 : seat), heights.getMin(), 1e-5, state::toString);
                    }
                }
            }
        });
    }

    @Test
    void fabricAndSodiumLowerBothTheLampAndItsEmissiveSurfacesWithTheDesk() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var supports = new ArrayList<BlockState>();
            var board = Oikos.POLISHED.get("oak_polished_layer").defaultBlockState();
            for (int i = 1; i <= 8; i++) supports.add(board.setValue(WoodLayerBlock.LAYERS, i));
            supports.add(Blocks.OAK_SLAB.defaultBlockState());
            supports.add(board.setValue(WoodLayerBlock.TOP, true));
            for (var piece : Oikos.BEDROOM) {
                if (!piece.wood().equals("oak") || !piece.style().equals("modern")) continue;
                if (piece instanceof BedsideBlock bedside) supports.add(bedside.defaultBlockState());
                if (piece instanceof DressingTableBlock table) supports.add(table.defaultBlockState());
            }
            for (var block : Oikos.LIGHTS) {
                if (!block.deskMounted()) continue;
                var base = bake(block.fixture().id, Direction.NORTH, atlas[0]);
                var lamp = block.defaultBlockState();
                var model = wrap(models, base, BlockModelShaper.stateToModelLocation(lamp), atlas);
                var full = model.getQuads(lamp, null, null);
                for (var support : supports) {
                    var cells = Map.of(POS, lamp, POS.below(), support);
                    var world = (BlockAndTintGetter) Proxy.newProxyInstance(getClass().getClassLoader(),
                            new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> cells.getOrDefault(args[0], Blocks.AIR.defaultBlockState()));
                    float shift = (float) support.getShape(world, POS.below()).max(Direction.Axis.Y) - 1;
                    var sodium = new ArrayList<BakedQuad>();
                    new SodiumTerrain(world, POS).render(() -> sodium.addAll(model.getQuads(lamp, null, null)));
                    assertEquals(full.size(), sodium.size());
                    int[] index = {0};
                    float[] foot = {1};
                    render(cells, POS, model).forEach(q -> {
                        var original = full.get(index[0]);
                        var moved = sodium.get(index[0]++);
                        assertSame(original.getSprite(), moved.getSprite());
                        // The same dye is used on both switch states. Light is carried by the material.
                        assertEquals(original.getSprite() == atlas[1] || original.getSprite() == atlas[3]
                                && lamp.getValue(PictureLightBlock.LIT), q.material().emissive());
                        assertEquals(q.material().emissive(), moved.getVertices()[6] == 0xf000f0);
                        for (int i = 0; i < 4; i++) {
                            assertEquals(Float.intBitsToFloat(original.getVertices()[8*i + 1]) + shift, q.y(i));
                            assertEquals(q.y(i), Float.intBitsToFloat(moved.getVertices()[8*i + 1]));
                            assertEquals(q.x(i), Float.intBitsToFloat(original.getVertices()[8*i]));
                            assertEquals(q.z(i), Float.intBitsToFloat(original.getVertices()[8*i + 2]));
                            foot[0] = Math.min(foot[0], q.y(i));
                        }
                    });
                    assertEquals(full.size(), index[0]);
                    assertEquals(shift, foot[0]);
                }
            }
        });
    }

    @Test
    void bothRenderersFollowFreestandingMountsAndSculptureArms() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var block : Oikos.LIGHTS) {
                if (!block.wallMounted()) continue;
                var base = bake(block.fixture().id, Direction.NORTH, atlas[0]);
                for (var front : Direction.Plane.HORIZONTAL) {
                    for (var size : PictureLightBlock.SIZE.getPossibleValues()) {
                        var lamp = block.defaultBlockState().setValue(PictureLightBlock.FACING, front).setValue(PictureLightBlock.SIZE, size);
                        for (int offset : new int[]{0, 4, 7}) {
                            var state = lamp.setValue(PictureLightBlock.OFFSET, offset);
                            verifyAperture(models, base, atlas, state, front, offset);
                            if (block.fixture().picture()) {
                                verifyAperture(models, base, atlas, state.setValue(PictureLightBlock.EXTENDED, true),
                                        front, offset);
                            }
                        }
                    }
                }
            }
        });
    }

    private void verifyAperture(OikosClient.Models models, BakedModel base, TextureAtlasSprite[] atlas,
                                BlockState state, Direction front, int offset) {
        var model = models.wrap(base, BlockModelShaper.stateToModelLocation(state), null, texture -> {
            var path = texture.texture().getPath();
            return path.endsWith("_lit") || path.contains("/flame") || path.contains("/heart") ? atlas[1] : atlas[0];
        });
        var cells = Map.of(POS, state);
        var world = (BlockAndTintGetter) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) ->
                cells.getOrDefault(args[0], Blocks.AIR.defaultBlockState()));
        var baked = new ArrayList<BakedQuad>();
        new SodiumTerrain(world, POS).render(() -> baked.addAll(model.getQuads(state, null, null)));
        int[] count = {0};
        double[] limits = {1, 1, -1};
        render(cells, POS, model).forEach(q -> {
            var other = baked.get(count[0]++);
            for (int i = 0; i < 4; i++) {
                assertEquals(q.x(i), Float.intBitsToFloat(other.getVertices()[i*8]));
                assertEquals(q.z(i), Float.intBitsToFloat(other.getVertices()[i*8+2]));
                double d = .5 + (q.x(i)-.5)*front.getStepX() + (q.z(i)-.5)*front.getStepZ();
                limits[0] = Math.min(limits[0], d);
                if (q.material().emissive()) {
                    limits[1] = Math.min(limits[1], d);
                    limits[2] = Math.max(limits[2], d);
                }
            }
        });
        assertEquals(count[0], baked.size());
        assertEquals(-offset / 8., limits[0], .25/64, state::toString);
        double depth = PictureLightBlock.sourceDepth(state) - offset / 8.;
        assertTrue(depth >= limits[1] - 1./64 && depth <= limits[2] + 1./64, state::toString);
    }

    @Test
    void everySpigotReachesTheTimberAtAllEightThicknesses() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var block : Oikos.LIGHTS) {
                var fixture = block.fixture();
                if (fixture.mount != LightFixture.Mount.WALL || fixture == LightFixture.GEORGIAN_PICTURE) continue;
                var base = bake(fixture.id, Direction.NORTH, atlas[0]);
                for (var front : Direction.Plane.HORIZONTAL) {
                    var state = block.defaultBlockState().setValue(PictureLightBlock.FACING, front);
                    var model = wrap(models, base, BlockModelShaper.stateToModelLocation(state), atlas);
                    for (int i = 1; i <= 8; i++) {
                        var wall = Oikos.PANELLING.get(0).defaultBlockState()
                                .setValue(PanellingBlock.FACING, front).setValue(PanellingBlock.LAYERS, i);
                        Map<BlockPos, BlockState> cells = Map.of(POS, state, POS.relative(front.getOpposite()), wall);
                        var world = (BlockAndTintGetter) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> cells.getOrDefault(args[0], Blocks.AIR.defaultBlockState()));
                        var baked = new ArrayList<BakedQuad>();
                        new SodiumTerrain(world, POS).render(() -> baked.addAll(model.getQuads(state, null, null)));
                        double[] min = {1};
                        int[] count = {0};
                        render(cells, POS, model).forEach(q -> {
                            var other = baked.get(count[0]++);
                            for (int j = 0; j < 4; j++) {
                                assertEquals(q.x(j), Float.intBitsToFloat(other.getVertices()[j*8]));
                                assertEquals(q.z(j), Float.intBitsToFloat(other.getVertices()[j*8+2]));
                                double d = .5 + (q.x(j)-.5)*front.getStepX() + (q.z(j)-.5)*front.getStepZ();
                                min[0] = Math.min(min[0], d);
                            }
                        });
                        assertEquals(baked.size(), count[0]);
                        assertEquals(-(8 - i)/8.0 - PanellingMeshes.woodRecess(8.2f, i) - .03/64, min[0], 1e-6);
                    }
                }
            }
        });
    }
}

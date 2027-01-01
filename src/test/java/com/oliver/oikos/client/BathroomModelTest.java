package com.oliver.oikos.client;

import net.minecraft.resources.ResourceLocation;
import com.oliver.oikos.BathroomBlock;
import com.oliver.oikos.Oikos;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.util.TriState;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.DoubleSummaryStatistics;
import java.util.HashMap;
import java.util.Map;

import static com.oliver.oikos.client.BookshelfPreviewTest.bake;
import static com.oliver.oikos.client.BookshelfPreviewTest.withAtlas;
import static org.junit.jupiter.api.Assertions.*;

class BathroomModelTest {
    private static final int WATER_COLOR = 0x348ace;

    private static BlockAndTintGetter world(BlockState state, BlockPos pos, int joins) {
        var cells = new HashMap<BlockPos, BlockState>();
        var left = state.getValue(BathroomBlock.FACING).getClockWise();
        cells.put(pos, state);
        Direction front = state.getValue(BathroomBlock.FACING);
        if ((joins & BathroomBlock.FRONT) != 0) cells.put(pos.relative(front), state);
        if ((joins & BathroomBlock.BACK) != 0) cells.put(pos.relative(front.getOpposite()), state);
        if ((joins & 1) != 0) cells.put(pos.relative(left), state);
        if ((joins & 2) != 0) cells.put(pos.relative(left.getOpposite()), state);
        return (BlockAndTintGetter) Proxy.newProxyInstance(BathroomModelTest.class.getClassLoader(),
                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getBlockState" -> cells.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
                    case "getBlockTint" -> WATER_COLOR;
                    default -> throw new AssertionError(method);
                });
    }

    private static Mesh render(BlockAndTintGetter world, BlockPos pos, BlockState state, BathroomModel model) {
        var sink = IndigoRenderer.INSTANCE.meshBuilder();
        var context = (RenderContext) Proxy.newProxyInstance(BathroomModelTest.class.getClassLoader(),
                new Class<?>[]{RenderContext.class}, (proxy, method, args) -> {
                    assertEquals("getEmitter", method.getName());
                    return sink.getEmitter();
                });
        model.emitBlockQuads(world, state, pos, null, context);
        return sink.build();
    }

    @Test
    void joinedAndSingleFixturesSeparateGlassCeramicMetalAndShaderWater() {
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var shells = new HashMap<String, Mesh>();
            var scratch = new SodiumTerrain.Scratch();
            for (var block : Oikos.BATHROOMS) {
                var fallback = bake("bathroom/ceramic_off", Direction.NORTH, sprites[0]);
                var item = models.wrap(fallback, new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath("oikos", block.path()), "inventory"),
                        null, id -> switch (id.texture().toString()) {
                            case "oikos:block/bathroom/palette" -> sprites[0];
                            case "oikos:block/cabinet/brass" -> sprites[1];
                            case "minecraft:block/water_still" -> sprites[2];
                            default -> throw new AssertionError(id);
                        });
                assertTrue(((net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel) item).isVanillaAdapter());
                assertFalse(item.getQuads(null, null, null).isEmpty());
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    var id = BlockModelShaper.stateToModelLocation(state);
                    var model = assertInstanceOf(BathroomModel.class,
                            models.wrap(fallback, id, null, unused -> fail("reloaded a shared texture")));
                    assertTrue(SodiumTerrain.furniture(model));
                    boolean large = state.hasProperty(BathroomBlock.LARGE) && state.getValue(BathroomBlock.LARGE);
                    boolean middle = state.hasProperty(BathroomBlock.MIDDLE) && state.getValue(BathroomBlock.MIDDLE);
                    boolean second = middle || BathroomBlock.isPaired(state) && state.getValue(BathroomBlock.SECONDARY);
                    boolean sink = block.fixture() == BathroomBlock.Fixture.SINK;
                    boolean counter = state.hasProperty(BathroomBlock.PEDESTAL) && !state.getValue(BathroomBlock.PEDESTAL);
                    boolean bronze = state.hasProperty(BathroomBlock.BRONZE) && state.getValue(BathroomBlock.BRONZE);
                    boolean bath = block.fixture() == BathroomBlock.Fixture.BATH;
                    boolean shower = block.fixture() == BathroomBlock.Fixture.SHOWER;
                    boolean wet = state.getValue(BathroomBlock.ON);
                    assertEquals(shower ? 16 : bath ? 4 : 1, model.parts.length);
                    for (int mask = 0; mask < model.parts.length; mask++) {
                        String key = block.path() + state.getValue(BathroomBlock.FACING) + large + (middle ? 2 : second ? 1 : 0) + counter + mask;
                        Mesh shell = model.parts[mask][0];
                        assertSame(shells.computeIfAbsent(key, k -> shell), shell);
                        var pos = new BlockPos(15, 63, -16);
                        var world = world(state, pos, mask);
                        int actual = shower && state.getValue(BathroomBlock.SECONDARY) && state.getValue(BathroomBlock.OPEN_BACK)
                                ? mask | BathroomBlock.BACK : mask;
                        assertEquals(actual, BathroomBlock.joins(world, pos, state));
                        boolean rearWall = shower && (actual & BathroomBlock.BACK) == 0;
                        boolean tall = (sink && !counter) || block.fixture() == BathroomBlock.Fixture.TOILET;
                        var height = new DoubleSummaryStatistics();
                        int[] counts = new int[6];
                        var streamDepth = new DoubleSummaryStatistics();
                        var streamAcross = new DoubleSummaryStatistics();
                        var ceramicHeight = new DoubleSummaryStatistics();
                        Direction front = state.getValue(BathroomBlock.FACING);
                        render(world, pos, state, model).forEach(q -> {
                            assertEquals(1, q.faceNormal().length(), .015, id::toString);
                            boolean liquid = q.tag() == 0x0DAF0001;
                            assertEquals(liquid || q.tag() == FurnitureMeshes.GLASS
                                    ? BlendMode.TRANSLUCENT : BlendMode.SOLID, q.material().blendMode());
                            counts[liquid ? 5 : q.tag()]++;
                            for (int i = 0; i < 4; i++) {
                                double reach = sink ? .75 : bath ? .25 : 0;
                                assertTrue(q.x(i) >= -reach && q.x(i) <= 1 + reach);
                                height.accept(q.y(i));
                                // Measure the bowl in front of the deck. Period handles have little
                                // white porcelain buttons of their own, above the rim.
                                if (sink && q.tag() == FurnitureMeshes.PALETTE
                                        && (q.x(i) - .5) * front.getStepX() + (q.z(i) - .5) * front.getStepZ() >= 0)
                                    ceramicHeight.accept(64 * q.y(i));
                                if (liquid && (bath || sink) && q.y(i) * 64 > (bath ? 32 : counter ? 10 : 59)) {
                                    var right = front.getCounterClockWise();
                                    streamAcross.accept(64 * ((q.x(i) - .5) * right.getStepX()
                                            + (q.z(i) - .5) * right.getStepZ()));
                                }
                                assertTrue(q.y(i) >= 0 && q.y(i) <= (tall ? 1.5 : shower && !second ? 67 / 64d : 1), id::toString);
                                assertTrue(q.z(i) >= -reach && q.z(i) <= 1 + reach);
                                if (counter) assertTrue(q.y(i) < .42);
                                if (liquid) {
                                    if (bath && q.y(i) * 64 > BathroomSpray.BATH.pool) {
                                        assertTrue(second);
                                        streamDepth.accept(96 - 64 * ((q.x(i) - .5) * front.getStepX()
                                                + (q.z(i) - .5) * front.getStepZ()));
                                    }
                                    assertEquals(WATER_COLOR, q.color(i) & 0xffffff);
                                    assertTrue(q.hasNormal(i));
                                    assertTrue(q.material().disableDiffuse());
                                    assertEquals(TriState.FALSE, q.material().ambientOcclusion());
                                    assertTrue(q.u(i) >= sprites[2].getU0() && q.u(i) <= sprites[2].getU1());
                                    assertTrue(q.v(i) >= sprites[2].getV0() && q.v(i) <= sprites[2].getV1(), id::toString);
                                }
                            }
                        });
                        if (sink) {
                            assertEquals(counter ? 15 : 64, ceramicHeight.getMax(), .01, id::toString);
                            if (wet) assertEquals(BathroomBlock.offsetUnits(state),
                                    (streamAcross.getMin() + streamAcross.getMax()) / 2, .01, id::toString);
                        }
                        if (tall) assertEquals((sink ? 76 : 86) / 64d, height.getMax(), 1e-5, id::toString);
                        if (block.fixture() == BathroomBlock.Fixture.BIDET)
                            assertEquals(1.0, height.getMax(), 1e-5, id::toString);
                        if (!shower || !second || rearWall && !middle) assertEquals(bronze, counts[2] == 0, id::toString);
                        assertEquals(shower && (mask & 3) != 3, counts[3] > 0);
                        assertEquals(wet && (!shower || !second || rearWall), counts[5] > 0, id::toString);
                        if (shower && second && mask == 15) assertEquals(0, height.getCount());
                        if (bath) {
                            boolean tap = second && mask != BathroomBlock.LEFT;
                            if (!bronze) assertEquals(tap, counts[4] > 0);
                            assertEquals(wet && tap, streamDepth.getCount() > 0);
                            if (wet && tap) {
                                assertEquals(mask == BathroomBlock.RIGHT ? 32 : 0,
                                        (streamAcross.getMin() + streamAcross.getMax()) / 2, .01, id::toString);
                                // The moving drops must land under the actual spout in every orientation.
                                assertEquals(BathroomSpray.BATH.depth,
                                        (streamDepth.getMin() + streamDepth.getMax()) / 2, .01);
                            }
                        }
                        var terrain = new SodiumTerrain(world, pos, scratch);
                        var baked = new ArrayList<BakedQuad>();
                        terrain.render(() -> baked.addAll(model.getQuads(state, null, null)));
                        assertEquals(counts[3]+counts[5], terrain.glass.size());
                        assertEquals(counts[2]+counts[3]+counts[4]+counts[5], baked.size());
                        assertEquals(counts[4], baked.stream().filter(q -> q.getSprite() == sprites[1]).count());
                        assertEquals(counts[5], baked.stream().filter(q -> q.getSprite() == sprites[2]).count());
                    }
                }
            }
            // Shared across offsets, wet settings and bronze finishes.
            assertEquals(3 * (48 + 8 + 4 + 2) * 4, shells.size());
        });
    }
}

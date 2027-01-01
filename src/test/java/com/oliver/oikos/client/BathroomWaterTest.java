package com.oliver.oikos.client;

import com.oliver.oikos.BathroomBlock;
import com.oliver.oikos.Oikos;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.BlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class BathroomWaterTest {
    @BeforeAll
    static void register() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(ResourceLocation.fromNamespaceAndPath("oikos", "furniture"))) new Oikos().onInitialize();
    }

    @Test
    void onlyRunningPrimariesEmitAndTheirLandingPointRotatesWithTheTaps() {
        BlockPos pos = new BlockPos(15, 66, -16);
        for (var block : Oikos.BATHROOMS) {
            var off = block.defaultBlockState();
            assertFalse(BathroomWater.running(off));
            for (Direction front : Direction.Plane.HORIZONTAL) {
                var state = off.setValue(BathroomBlock.ON, true).setValue(BathroomBlock.FACING, front);
                assertTrue(BathroomWater.running(state));
                if (state.hasProperty(BathroomBlock.SECONDARY)) {
                    assertFalse(BathroomWater.running(state.cycle(BathroomBlock.SECONDARY)));
                }
                var source = BathroomWater.Source.at(pos, state);
                Vec3 landing = source.surface().subtract(Vec3.atBottomCenterOf(pos)).scale(64);
                double depth = 32 - landing.dot(Vec3.atLowerCornerOf(front.getNormal()));
                var spray = source.spray();
                assertEquals(spray.depth, depth);
                if (spray == BathroomSpray.SINK) {
                    var raised = BathroomWater.Source.at(pos, state.setValue(BathroomBlock.PEDESTAL, true));
                    var lowered = BathroomWater.Source.at(pos, state.setValue(BathroomBlock.PEDESTAL, false));
                    assertEquals(pos.getY() + 59 / 64d, raised.surface().y);
                    assertEquals(raised.surface().add(0, -49 / 64d, 0), lowered.surface());
                } else {
                    assertEquals(spray.pool, landing.y);
                }
                assertEquals(spray.height, spray.elevation(0));
                assertEquals(0, spray.elevation(1));
                int across = 0;
                if (block.fixture() == BathroomBlock.Fixture.SINK) {
                    var big = BathroomWater.Source.at(pos, state.setValue(BathroomBlock.LARGE, true));
                    assertEquals(source.surface(), big.surface());
                    for (var shift : BathroomBlock.Offset.values()) {
                        var shifted = big.state().setValue(BathroomBlock.OFFSET, shift);
                        var expected = source.surface().relative(front.getCounterClockWise(), BathroomBlock.offsetUnits(shifted) / 64d);
                        assertEquals(expected, BathroomWater.Source.at(pos, shifted).surface());
                    }
                }
                assertEquals(across, landing.dot(Vec3.atLowerCornerOf(front.getCounterClockWise().getNormal())));
                if (block.fixture() == BathroomBlock.Fixture.BATH) {
                    assertEquals(pos.relative(front.getOpposite()), BlockPos.containing(source.surface()));
                }
            }
        }
    }

    @Test
    void joiningCentresBathTapsAndKeepsShowerHeadsAtTheRear() {
        var cells = new HashMap<BlockPos, BlockState>();
        var view = (BlockGetter) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{BlockGetter.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getHeight")) return 384;
                    assertEquals("getBlockState", method.getName());
                    return cells.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
                });
        for (var block : Oikos.BATHROOMS) {
            boolean shower = block.fixture() == BathroomBlock.Fixture.SHOWER;
            if (!shower && block.fixture() != BathroomBlock.Fixture.BATH) continue;
            for (Direction front : Direction.Plane.HORIZONTAL) {
                cells.clear();
                var state = block.defaultBlockState().setValue(BathroomBlock.ON, true).setValue(BathroomBlock.FACING, front);
                var side = BathroomBlock.partnerSide(state);
                var left = new BlockPos(15, 66, -16);
                var right = left.relative(front.getCounterClockWise());
                cells.put(right, state);
                cells.put(right.relative(side), state.cycle(BathroomBlock.SECONDARY));
                var source = BathroomWater.Source.at(right, state);
                assertTrue(source.hasOutlet(view));
                cells.put(left, state);
                cells.put(left.relative(side), state.cycle(BathroomBlock.SECONDARY));
                assertTrue(BathroomWater.Source.at(left, state).hasOutlet(view));
                assertEquals(shower, source.hasOutlet(view));
                if (!shower) {
                    var centre = BathroomWater.Source.at(left, state).resolve(view);
                    assertEquals(source.surface().relative(front.getClockWise(), .5), centre.surface());
                    assertNull(source.resolve(view));
                }
                if (shower) {
                    var top = state.cycle(BathroomBlock.SECONDARY);
                    cells.put(right.above(), top.setValue(BathroomBlock.MIDDLE, true));
                    cells.put(right.above(2), top.setValue(BathroomBlock.MIDDLE, true));
                    cells.put(right.above(3), top.setValue(BathroomBlock.EXTENSION, true));
                    assertEquals(source.spray().height + 128, source.resolve(view).height());
                    cells.put(right.above(), top);
                    cells.remove(right.above(2));
                    cells.remove(right.above(3));
                    var behind = right.relative(front.getOpposite());
                    cells.put(behind, state);
                    cells.put(behind.above(), state.cycle(BathroomBlock.SECONDARY));
                    assertFalse(source.hasOutlet(view));
                    assertTrue(BathroomWater.Source.at(behind, state).hasOutlet(view));
                    cells.remove(behind);
                    cells.remove(behind.above());
                }
                cells.remove(left);
                cells.remove(left.relative(side));
                assertTrue(source.hasOutlet(view));
            }
        }
    }

    @Test
    void airborneDropsStayBetweenOutletAndPoolAndRipplesAreFlat() {
        try (var storage = new com.mojang.blaze3d.vertex.ByteBufferBuilder(16384)) {
        var format = DefaultVertexFormat.NEW_ENTITY;
        int stride = format.getVertexSize();
        for (BathroomSpray spray : BathroomSpray.values()) {
            for (float t = 0; t < 12; t += .25f) {
                int normal = 0;
                for (boolean reduced : new boolean[]{false, true}) {
                    var buffer = new BufferBuilder(storage, VertexFormat.Mode.QUADS, format);
                    var batch = new BathroomSpray.Batch(buffer, new PoseStack().last(), 0, .6F, .8F);
                    spray.emit(batch, t, reduced);
                    var built = buffer.buildOrThrow();
                    var vertices = built.vertexBuffer();
                    int count = vertices.remaining() / (4 * stride);
                    if (!reduced) normal = count;
                    else assertTrue(count < normal);
                    assertTrue(count > 0 && count <= 52);
                    boolean ripple = false;
                    for (int i = 0; i < vertices.limit(); i += 4 * stride) {
                        boolean ring = vertices.getFloat(i + 16) == .5f;
                        ripple |= ring;
                        for (int j = i; j < i + 4 * stride; j += stride) {
                            float y = vertices.getFloat(j + 4);
                            if (ring) assertEquals(.3f, y);
                            else assertTrue(y >= 0 && y <= spray.height);
                        }
                    }
                    assertTrue(ripple);
                    built.close();
                }
            }
            }
        }
    }
}

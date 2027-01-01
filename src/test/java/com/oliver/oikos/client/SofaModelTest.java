package com.oliver.oikos.client;

import net.minecraft.resources.ResourceLocation;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.SilkColour;
import com.oliver.oikos.SofaBlock;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.oliver.oikos.client.BookshelfDoorPreviewTest.render;
import static com.oliver.oikos.client.BookshelfPreviewTest.*;
import static org.junit.jupiter.api.Assertions.*;

class SofaModelTest {
    private static final BlockPos START = new BlockPos(-16, 64, 15);
    private static final int SILK = 108;

    private static int slot(String path) {
        if (path.equals("block/cabinet/brass")) return BRASS;
        for (var colour : SilkColour.values()) {
            if (path.equals("block/" + colour.path(false))) return SILK + 2 * colour.ordinal();
            if (path.equals("block/" + colour.path(true))) return SILK + 2 * colour.ordinal() + 1;
        }
        var parts = path.split("/");
        return timberOffset(parts[1]) + Integer.parseInt(parts[2]);
    }

    private static BlockAndTintGetter view(Map<BlockPos, BlockState> row) {
        return (BlockAndTintGetter) Proxy.newProxyInstance(SofaModelTest.class.getClassLoader(),
            new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> {
                assertEquals("getBlockState", method.getName());
                return row.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
            });
    }

    @Test void inventoryAndEverySingleSeatUseTheSelectedSilkAndWood() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            assertEquals(9, Oikos.SOFAS.size());
            for (var seat : Oikos.SOFAS) {
                var base = bake(seat.path(), Direction.NORTH, atlas[timberOffset(seat.wood())]);
                var item = assertInstanceOf(SofaModel.class, models.wrap(base,
                        new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath("oikos", seat.path()), "inventory"), null,
                        texture -> atlas[slot(texture.texture().getPath())]));
                assertTrue(item.isVanillaAdapter());
                var icon = item.getQuads(null, null, null);
                assertSame(icon, item.getQuads(null, null, null));
                var sink = IndigoRenderer.INSTANCE.meshBuilder();
                var context = (RenderContext) Proxy.newProxyInstance(getClass().getClassLoader(),
                        new Class<?>[]{RenderContext.class}, (proxy, method, args) -> {
                            assertEquals("getEmitter", method.getName());
                            return sink.getEmitter();
                        });
                item.emitItemQuads(seat.asItem().getDefaultInstance(), null, context);
                check(sink.build(), icon, seat.defaultBlockState(), null, null);
                for (var dye : SilkColour.values()) {
                    var state = seat.defaultBlockState().setValue(SofaBlock.SILK, dye);
                    var model = assertInstanceOf(SofaModel.class, models.wrap(base, BlockModelShaper.stateToModelLocation(state), null,
                            texture -> atlas[slot(texture.texture().getPath())]));
                    var single = model.getQuads(state, null, null);
                    assertTrue(icon.size() > single.size(), "The two-seat icon should include both halves");
                    assertTrue(single.size() > 0);
                    assertTrue(model.getQuads(state, Direction.NORTH, null).isEmpty());
                    // The inventory uses tile zero. Compare world grain at the same coordinates.
                    var row = Map.of(START, state);
                    var mesh = render(row, START, model);
                    new SodiumTerrain(view(row), START).render(() ->
                            check(mesh, model.getQuads(state, null, null), state, null, null));
                }
            }
        });
    }

    @Test void joinedPairsAndRepeatedCentresMatchAcrossChunkEdgesOnBothRenderers() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var scratch = new SodiumTerrain.Scratch();
            var dyes = SilkColour.values();
            int index = 0;
            for (var seat : Oikos.SOFAS) for (var front : Direction.Plane.HORIZONTAL) {
                var state = seat.defaultBlockState().setValue(SofaBlock.FACING, front)
                        .setValue(SofaBlock.SILK, dyes[index++ % dyes.length]);
                var model = assertInstanceOf(SofaModel.class, models.wrap(
                        bake(seat.path(), front, atlas[timberOffset(seat.wood())]), BlockModelShaper.stateToModelLocation(state), null,
                        texture -> atlas[slot(texture.texture().getPath())]));
                assertTrue(SodiumTerrain.furniture(model));
                var right = front.getCounterClockWise();
                for (int length : new int[]{2, 4}) {
                    var row = new HashMap<BlockPos, BlockState>();
                    for (int i = 0; i < length; ++i) row.put(START.relative(right, i), state);
                    var world = view(row);
                    Joint previous = null;
                    for (int i = 0; i < length; ++i) {
                        var pos = START.relative(right, i);
                        var mesh = render(row, pos, model);
                        Joint left = previous, next = i + 1 < length ? new Joint() : null;
                        new SodiumTerrain(world, pos, scratch).render(() ->
                                check(mesh, model.getQuads(state, null, null), state, left, next));
                        if (left != null) assertTrue(left.open.isEmpty(), state::toString);
                        if (next != null) assertFalse(next.open.isEmpty(), state::toString);
                        previous = next;
                    }
                }
            }
        });
    }

    // A cut edge from one seat must meet the reverse edge on the next, in the same material.
    private record Edge(int material, float y, float depth, float otherY, float otherDepth) {}
    private static final class Joint {
        private final Map<Edge, Integer> open = new HashMap<>();

        void add(QuadView q, int material, Direction side) {
            boolean eastWest = side.getAxis() == Direction.Axis.X;
            int plane = side.getStepX() + side.getStepZ() > 0 ? 1 : 0;
            for (int i = 0; i < 4; i++) {
                int j = (i + 1) % 4;
                if ((eastWest ? q.x(i) : q.z(i)) != plane || (eastWest ? q.x(j) : q.z(j)) != plane) continue;
                float a = eastWest ? q.z(i) : q.x(i), b = eastWest ? q.z(j) : q.x(j);
                if (a == b && q.y(i) == q.y(j)) continue;
                boolean forward = a < b || a == b && q.y(i) < q.y(j);
                var edge = forward ? new Edge(material, q.y(i), a, q.y(j), b)
                        : new Edge(material, q.y(j), b, q.y(i), a);
                if (open.merge(edge, forward ? 1 : -1, Integer::sum) == 0) open.remove(edge);
            }
        }
    }

    private static void check(Mesh mesh, List<BakedQuad> baked, BlockState state, Joint left, Joint right) {
        var seat = (SofaBlock) state.getBlock();
        int timber = timberOffset(seat.wood());
        int dye = SILK + 2 * state.getValue(SofaBlock.SILK).ordinal();
        Direction front = state.getValue(SofaBlock.FACING);
        int[] data = new int[QuadView.VANILLA_QUAD_STRIDE];
        int[] count = {0}, cloth = {0}, wood = {0}, smooth = {0};
        mesh.forEach(q -> {
            var quad = baked.get(count[0]++);
            q.toVanilla(data, 0);
            assertArrayEquals(data, quad.getVertices());
            int tile = Math.round(quad.getSprite().getU0() * SLOTS);
            int material = tile;
            if (tile == dye || tile == dye + 1) cloth[0]++;
            else if (tile != BRASS) {
                assertTrue(tile >= timber && tile < timber + Synapheia.TILES, state::toString);
                wood[0]++;
                material = q.color(0);
            }
            if (left != null) left.add(q, material, front.getClockWise());
            if (right != null) right.add(q, material, front.getCounterClockWise());
            var normal = q.faceNormal();
            assertEquals(1, normal.length(), .015);
            for (int i = 0; i < 4; i++) {
                assertTrue(q.x(i) >= 0 && q.x(i) <= 1 && q.z(i) >= 0 && q.z(i) <= 1);
                assertTrue(q.y(i) >= 0 && q.y(i) <= 1.6);
                assertTrue(q.u(i) * SLOTS >= tile && q.u(i) * SLOTS <= tile + 1);
                assertTrue(q.v(i) >= 0 && q.v(i) <= 1);
                assertTrue(q.hasNormal(i));
                float x = q.normalX(i), y = q.normalY(i), z = q.normalZ(i);
                assertEquals(1, x*x + y*y + z*z, .04);
                float dot = x*normal.x() + y*normal.y() + z*normal.z();
                assertTrue(dot > 0, "A vertex normal points into the seat");
                if (tile == dye && dot < .96f) smooth[0]++;
            }
        });
        assertEquals(baked.size(), count[0]);
        assertTrue(cloth[0] > 0 && smooth[0] > 0, state::toString);
        if (left == null || right == null) assertTrue(wood[0] > 0, state::toString);
    }
}

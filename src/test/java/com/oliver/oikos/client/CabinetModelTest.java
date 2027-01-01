package com.oliver.oikos.client;

import com.oliver.oikos.CabinetBlock;
import com.oliver.oikos.Oikos;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.oliver.oikos.client.BookshelfPreviewTest.timberOffset;
import static com.oliver.oikos.CabinetBlock.PART;
import static com.oliver.oikos.CabinetBlock.Part;
import static com.oliver.oikos.client.BookshelfPreviewTest.*;
import static org.junit.jupiter.api.Assertions.*;

class CabinetModelTest {
    private static final BlockPos POS = new BlockPos(15, 64, -16);

    // Apply the model's transform to a copy, as Indigo does before its lighting pass.
    private static Mesh render(CabinetModel model, BlockState state, boolean blocked) {
        var loader = CabinetModelTest.class.getClassLoader();
        var world = (BlockAndTintGetter) Proxy.newProxyInstance(loader, new Class<?>[]{BlockAndTintGetter.class},
                (proxy, method, args) -> { throw new AssertionError("Unexpected world read " + method); });
        var renderer = IndigoRenderer.INSTANCE;
        var input = renderer.meshBuilder();
        var output = renderer.meshBuilder();
        RenderContext.QuadTransform[] transform = new RenderContext.QuadTransform[1];
        var context = (RenderContext) Proxy.newProxyInstance(loader, new Class<?>[]{RenderContext.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getEmitter" -> input.getEmitter();
                    case "isFaceCulled" -> blocked;
                    case "hasTransform" -> false;
                    case "pushTransform" -> {
                        transform[0] = (RenderContext.QuadTransform) args[0];
                        yield null;
                    }
                    case "popTransform" -> {
                        var out = output.getEmitter();
                        input.build().forEach(q -> {
                            out.copyFrom(q);
                            if (transform[0].transform(out)) out.emit();
                        });
                        transform[0] = null;
                        yield null;
                    }
                    default -> throw new AssertionError(method);
                });
        model.emitBlockQuads(world, state, POS, null, context);
        assertNull(transform[0]);
        return output.build();
    }

    private static int count(Mesh mesh) {
        int[] count = {0};
        mesh.forEach(q -> count[0]++);
        return count[0];
    }

    @Test
    void flatBrassAndGlazingKeepTheirLabPbrValuesThroughTheSwing() throws IOException {
        String path = "/assets/oikos/textures/block/cabinet/palette";
        try (var base = NativeImage.read(getClass().getResourceAsStream(path + ".png"));
             var spec = NativeImage.read(getClass().getResourceAsStream(path + "_s.png"));
             var normal = NativeImage.read(getClass().getResourceAsStream(path + "_n.png"))) {
            assertEquals(128, base.getWidth());
            assertEquals(128, base.getHeight());
            int[] colours = base.getPixelsRGBA(), materials = spec.getPixelsRGBA(), normals = normal.getPixelsRGBA();
            int panes = 0, brass = 0;
            for (int i = 0; i < colours.length; i++) {
                // NativeImage is ABGR. The entity translucent cull shader discards alpha below 0.1.
                assertTrue((colours[i] >>> 24) >= 26);
                assertEquals(0xffff8080, normals[i]);
                if (colours[i] == 0x1ad2bea0) {
                    assertEquals(0xff0000ff, materials[i]);
                    panes++;
                } else if (colours[i] == 0xff1da0e5) {
                    assertEquals(0xff00ffff, materials[i]);
                    brass++;
                }
            }
            assertEquals(16 * 16, panes);
            assertTrue(brass >= 16 * 16);
        }
    }

    @Test
    void allStatesShareGeometryAndUseTheAtlasOfTheCurrentReload() {
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            Set<String> requests = new HashSet<>();
            Set<Mesh> cases = new HashSet<>();
            Set<CabinetModel> unique = new HashSet<>();
            for (var block : Oikos.CABINETS) {
                String name = block.wood() + "_" + block.style() + "_cabinet";
                var fallback = bake(name, Direction.NORTH, sprites[0]);
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    var model = assertInstanceOf(CabinetModel.class, models.wrap(fallback, BlockModelShaper.stateToModelLocation(state),
                            null, texture -> {
                                String path = texture.texture().getPath();
                                assertTrue(requests.add(path), "repeated sprite lookup " + path);
                                if (path.equals("block/cabinet/palette")) return sprites[BRASS];
                                if (path.equals("block/cabinet/brass")) return sprites[BRASS-1];
                                int tile = Integer.parseInt(path.substring(path.lastIndexOf('/') + 1));
                                return sprites[timberOffset(path.split("/")[1]) + tile];
                            }));
                    assertFalse(model.isVanillaAdapter());
                    if (!unique.add(model)) continue;
                    cases.add(model.body);
                    state = block.defaultBlockState().setValue(CabinetBlock.FACING, state.getValue(CabinetBlock.FACING))
                            .setValue(PART, state.getValue(PART)).setValue(CabinetBlock.DISPLAY, 9);
                    var still = render(model, state, false);
                    var hidden = render(model, state, true);
                    assertEquals(count(model.body), count(hidden));
                    int shell = count(model.body) + count(model.left) + count(model.right);
                    if (block.style().equals("glazed")) {
                        assertTrue(count(still) > shell);
                        assertTrue(count(still) <= 450);
                    } else {
                        assertEquals(shell, count(still), "opaque leaves hide the entire display");
                    }
                    if (state.hasProperty(CabinetBlock.INLAY) && state.getValue(PART) == Part.SINGLE) {
                        assertTrue(count(render(model, state.setValue(CabinetBlock.INLAY, false), false)) < shell);
                    }
                    still.forEach(q -> {
                        assertEquals(q.tag() == CabinetMeshes.GLASS, q.material().blendMode() == BlendMode.TRANSLUCENT);
                        int sprite = (int) ((q.u(0) + q.u(1) + q.u(2) + q.u(3)) * SLOTS / 4);
                        int tile = Synapheia.repeatTileIndex(POS.getX(), POS.getY(), POS.getZ(), q.lightFace());
                        String wood = q.tag() == CabinetMeshes.INLAY ? Oikos.inlayWood(block.wood()) : block.wood();
                        int metal = q.tag() == CabinetMeshes.BRASS ? BRASS-1 : BRASS;
                        assertEquals(q.tag() >= CabinetMeshes.PALETTE ? metal : tile + timberOffset(wood), sprite);
                    });
                }
            }
            assertEquals(Oikos.CABINETS.size() * 4 * Part.values().length, unique.size(), "one model per style, wood, height and facing");
            assertEquals(4 * 4 * 6, cases.size(), "woods and both upper cupboards share case geometry");
            assertEquals(110, requests.size());
        });
    }

    @Test
    void eachIndependentCupboardKeepsItsOriginalDoorsInBothPoses() {
        withAtlas(sprites -> {
            var library = new CabinetMeshes(IndigoRenderer.INSTANCE, sprites[BRASS], sprites[BRASS-1]);
            for (var block : Oikos.CABINETS) {
                String name = block.wood() + "_" + block.style() + "_cabinet";
                for (var front : Direction.Plane.HORIZONTAL) {
                    var fallback = bake(name, front, sprites[0]);
                    var single = new CabinetModel(fallback, library, sprites, sprites, block.style(), front, Part.SINGLE);
                    var top = new CabinetModel(fallback, library, sprites, sprites, block.style(), front, Part.UPPER);
                    var crown = new CabinetModel(fallback, library, sprites, sprites, block.style(), front, Part.CROWN);
                    assertSame(top.body, crown.body, name);
                    for (var part : List.of(Part.BASE, Part.EXTRA)) {
                        var unit = new CabinetModel(fallback, library, sprites, sprites, block.style(), front, part);
                        assertNotSame(single.body, unit.body, name);
                        assertSame(single.left, unit.left, name);
                        assertSame(single.right, unit.right, name);
                        var state = block.defaultBlockState().setValue(CabinetBlock.FACING, front).setValue(PART, part);
                        var open = render(unit, state.setValue(CabinetBlock.OPEN, true), false);
                        var closed = render(unit, state, false);
                        var exposed = render(single, state.setValue(PART, Part.SINGLE).setValue(CabinetBlock.OPEN, true), false);
                        assertEquals(count(exposed) - count(single.body), count(open) - count(unit.body), name);
                        assertTrue(count(open) > count(closed), name);
                    }
                }
            }
        });
    }

    @Test
    void gothicSinglesKeepOneRemovableLozengeOnEachLeaf() {
        withAtlas(sprites -> {
            var library = new CabinetMeshes(IndigoRenderer.INSTANCE, sprites[BRASS], sprites[BRASS-1]);
            var front = Direction.NORTH;
            for (var leaf : List.of("left", "right")) {
                var mesh = library.group("gothic/single/" + leaf)[front.get2DDataValue()];
                float centre = leaf.equals("left") ? 17.8f : 46.2f;
                var points = new HashSet<InlayPoint>();
                mesh.forEach(q -> {
                    if (q.tag() != FurnitureMeshes.INLAY) return;
                    assertEquals(front, q.lightFace());
                    for (int i = 0; i < 4; i++) {
                        float x = (1 - q.x(i)) * 64, y = q.y(i) * 64;
                        assertTrue(Math.abs(x - centre) < .01f || y == 33, leaf);
                        points.add(new InlayPoint(x, y));
                    }
                });
                // Four tips on each rim, plus four on the small solid diamond.
                assertEquals(12, points.size(), leaf);
                assertTrue(points.stream().anyMatch(p -> p.y > 48), leaf);
                assertTrue(points.stream().anyMatch(p -> p.y < 18), leaf);
            }
            for (var block : Oikos.CABINETS) {
                if (!block.style().equals("gothic")) continue;
                var fallback = bake(block.wood() + "_gothic_cabinet", front, sprites[0]);
                for (var part : List.of(Part.SINGLE, Part.BASE, Part.EXTRA)) {
                    var model = new CabinetModel(fallback, library, sprites, sprites, block.style(), front, part);
                    for (boolean open : new boolean[]{false, true}) {
                        var state = block.defaultBlockState().setValue(PART, part).setValue(CabinetBlock.FACING, front)
                                .setValue(CabinetBlock.OPEN, open);
                        var plain = render(model, state.setValue(CabinetBlock.INLAY, false), false);
                        assertEquals(10, count(render(model, state, false)) - count(plain));
                    }
                }
            }
        });
    }

    private record InlayPoint(float x, float y) {}

    @Test
    void onlyFullyBlockedClosedFrontsSkipTheirGlassPass() {
        withAtlas(sprites -> {
            var library = new CabinetMeshes(IndigoRenderer.INSTANCE, sprites[BRASS], sprites[BRASS-1]);
            var block = Oikos.CABINETS.stream().filter(c -> c.style().equals("glazed")).findFirst().orElseThrow();
            var fallback = bake("oak_glazed_cabinet", Direction.NORTH, sprites[0]);
            var scratch = new SodiumTerrain.Scratch();
            for (var front : Direction.Plane.HORIZONTAL) {
                var model = new CabinetModel(fallback, library, sprites, sprites, "glazed", front, Part.SINGLE);
                for (var neighbour : List.of(Blocks.STONE, Blocks.GLASS, Blocks.STONE_SLAB, Oikos.PANELLING.get(0))) {
                    var world = (BlockAndTintGetter) Proxy.newProxyInstance(getClass().getClassLoader(),
                            new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> {
                                assertEquals("getBlockState", method.getName());
                                assertEquals(POS.relative(front), args[0]);
                                return neighbour.defaultBlockState();
                            });
                    for (boolean open : List.of(false, true)) {
                        var state = block.defaultBlockState().setValue(CabinetBlock.FACING, front).setValue(CabinetBlock.OPEN, open);
                        boolean hidden = neighbour == Blocks.STONE && !open;
                        var batches = new ArrayList<List<BakedQuad>>();
                        new SodiumTerrain(world, POS, scratch).render(() -> batches.add(model.getQuads(state, null, null)));
                        assertEquals(hidden ? 1 : 2, batches.size());
                        assertEquals(count(render(model, state, hidden)), batches.stream().mapToInt(List::size).sum());
                        if (hidden) assertEquals(count(model.body), batches.get(0).size());
                        else assertFalse(batches.get(1).isEmpty());
                    }
                }
            }
        });
    }

    @Test
    void workerStorageCannotAliasWithinEitherPassOrEscapeToPreviews() {
        withAtlas(sprites -> {
            var mesh = new CabinetMeshes(IndigoRenderer.INSTANCE, sprites[BRASS], sprites[BRASS-1]).display(6, true, Direction.NORTH);
            var scratch = new SodiumTerrain.Scratch();
            var first = new SodiumTerrain(null, POS, scratch);
            var quads = new SodiumTerrain.Quads(first, 1024);
            var reference = new SodiumTerrain.Quads(null, 1024);
            var next = new SodiumTerrain.Quads(new SodiumTerrain(null, POS, scratch), 1024);
            var secondWorker = new SodiumTerrain.Quads(new SodiumTerrain(null, POS, new SodiumTerrain.Scratch()), 1024);
            first.render(() -> {
                mesh.forEach(q -> {
                    quads.add(q, sprites[0]);
                    reference.add(q, sprites[0]);
                });
                if (!SodiumTerrain.glassPass()) first.glass.add(quads.get(0));
            });
            assertTrue(quads.size() > 1024);
            var buffers = new HashSet<int[]>();
            for (int i = 0; i < quads.size(); ++i) {
                var q = quads.get(i);
                var expected = reference.get(i);
                assertTrue(buffers.add(q.getVertices()));
                assertNotSame(expected.getVertices(), q.getVertices());
                assertArrayEquals(expected.getVertices(), q.getVertices());
                assertEquals(expected.getDirection(), q.getDirection());
                assertEquals(expected.getTintIndex(), q.getTintIndex());
                assertEquals(expected.isShade(), q.isShade());
            }
            mesh.forEach(q -> {
                next.add(q, sprites[0]);
                secondWorker.add(q, sprites[0]);
            });
            assertSame(quads.get(0).getVertices(), next.get(0).getVertices());
            assertNotSame(quads.get(0).getVertices(), secondWorker.get(0).getVertices());
        });
    }

    @Test
    void tenPairedDisplaysUseLowDetailOnlyBehindClosedGlass() {
        withAtlas(sprites -> {
            var library = new CabinetMeshes(IndigoRenderer.INSTANCE, sprites[BRASS], sprites[BRASS-1]);
            var block = Oikos.CABINETS.stream().filter(c -> c.style().equals("glazed")).findFirst().orElseThrow();
            var fallback = bake("oak_glazed_cabinet", Direction.NORTH, sprites[0]);
            for (var part : Part.values()) {
                BlockState state = block.defaultBlockState().setValue(PART, part);
                var model = new CabinetModel(fallback, library, sprites, sprites, "glazed", Direction.NORTH, part);
                for (int i = 0; i < 10; i++) {
                    int id = CabinetBlock.displayId(state.setValue(CabinetBlock.DISPLAY, i));
                    var low = library.display(id, false, Direction.NORTH);
                    var high = library.display(id, true, Direction.NORTH);
                    assertTrue(count(low) > 0 && count(low) <= 275);
                    assertTrue(count(high) > count(low));
                    assertEquals(count(model.body) + count(model.left) + count(model.right) + count(low),
                            count(render(model, state.setValue(CabinetBlock.DISPLAY, i), false)));
                    var openState = state.setValue(CabinetBlock.DISPLAY, i).setValue(CabinetBlock.OPEN, true);
                    var opened = render(model, openState, false);
                    assertEquals(count(model.body) + count(model.left) + count(model.right) + count(high),
                            count(opened), "resting open leaves are part of terrain");
                    var solid = new ArrayList<BakedQuad>();
                    var glass = new ArrayList<BakedQuad>();
                    new SodiumTerrain(null, POS).render(() -> {
                        assertTrue(model.getQuads(openState, Direction.UP, null).isEmpty());
                        var current = model.getQuads(openState, null, null);
                        (SodiumTerrain.glassPass() ? glass : solid).addAll(current);
                    });
                    assertNull(SodiumTerrain.current());
                    int[] transparent = {0};
                    opened.forEach(q -> {
                        if (q.tag() == CabinetMeshes.GLASS) transparent[0]++;
                    });
                    assertEquals(transparent[0], glass.size());
                    assertTrue(glass.size() > 0);
                    assertEquals(count(opened), solid.size() + glass.size());
                    for (BakedQuad q : solid) {
                        int[] data = q.getVertices();
                        for (int vertex = 0; vertex < 4; vertex++) {
                            float u = Float.intBitsToFloat(data[8 * vertex + 4]);
                            float v = Float.intBitsToFloat(data[8 * vertex + 5]);
                            assertTrue(u >= q.getSprite().getU0() - 1e-6 && u <= q.getSprite().getU1() + 1e-6,
                                    "projected wood must stay in the assigned tile");
                            assertTrue(v >= q.getSprite().getV0() - 1e-6 && v <= q.getSprite().getV1() + 1e-6);
                        }
                    }
                    boolean[] outside = {false};
                    opened.forEach(q -> {
                        for (int v = 0; v < 4; v++) if (q.z(v) < -.25) outside[0] = true;
                    });
                    assertTrue(outside[0], "an open leaf must project in front of the case");
                    for (Mesh mesh : new Mesh[]{low, high}) mesh.forEach(q -> {
                        assertTrue(q.faceNormal().isFinite());
                        // Indigo packs each normal component into one signed byte.
                        assertEquals(1, q.faceNormal().length(), Math.sqrt(3) / 127);
                        for (int k = 0; k < 4; k++) {
                            assertTrue(q.x(k) >= 0 && q.x(k) <= 1);
                            assertTrue(q.y(k) >= 0 && q.y(k) <= 1);
                            assertTrue(q.z(k) >= 0 && q.z(k) <= 1);
                        }
                    });
                }
            }
        });
    }

    @Test
    void bothRenderPathsSelectTheFullSixBySixAtlasAndProjectEveryBoard() {
        withAtlas(sprites -> {
            var models = new OikosClient.Models(null);
            for (var block : Oikos.CABINETS) {
                if (!block.style().equals("glazed")) continue;
                var fallback = bake(block.wood() + "_glazed_cabinet", Direction.NORTH, sprites[0]);
                for (Direction front : Direction.Plane.HORIZONTAL) {
                    var state = block.defaultBlockState().setValue(CabinetBlock.FACING, front);
                    var model = assertInstanceOf(CabinetModel.class, models.wrap(fallback, BlockModelShaper.stateToModelLocation(state),
                            null, texture -> {
                                String path = texture.texture().getPath();
                                if (path.endsWith("palette")) return sprites[BRASS];
                                if (path.endsWith("brass")) return sprites[BRASS-1];
                                return sprites[Integer.parseInt(path.substring(path.lastIndexOf('/') + 1))];
                            }));
                    for (Mesh mesh : new Mesh[]{model.body, model.left, model.right}) mesh.forEach(q -> {
                        if (q.tag() != CabinetMeshes.WOOD) return;
                        var face = q.lightFace();
                        for (int i = 0; i < 4; i++) {
                            assertEquals(Synapheia.u(face, q.x(i), q.z(i)) * 16, q.u(i), 1e-5);
                            assertEquals(Synapheia.v(face, q.y(i), q.z(i)) * 16, q.v(i), 1e-5);
                        }
                    });
                    var tiles = new HashSet<Integer>();
                    for (int i = -3; i < 3; i++) for (int j = -3; j < 3; j++) {
                        BlockPos pos = new BlockPos(i, j, i);
                        var quads = new ArrayList<BakedQuad>();
                        new SodiumTerrain(null, pos).render(() -> quads.addAll(model.getQuads(state, null, null)));
                        int tile = Synapheia.repeatTileIndex(i, j, i, front);
                        assertTrue(quads.stream().anyMatch(q -> q.getDirection() == front && q.getSprite() == sprites[tile]));
                        assertSame(sprites[tile], model.wood(CabinetMeshes.WOOD, pos, front));
                        tiles.add(tile);
                    }
                    assertEquals(36, tiles.size());
                }
            }
        });
    }

    @Test
    void sodiumOnlyRequestsGlassWhenNeededAndReleasesItsViewAfterFailure() {
        var runs = new int[1];
        new SodiumTerrain(null, POS).render(() -> runs[0]++);
        assertEquals(1, runs[0]);
        assertThrows(IllegalStateException.class, () -> new SodiumTerrain(null, POS).render(() -> {
            throw new IllegalStateException("cancelled rebuild");
        }));
        assertNull(SodiumTerrain.current());
    }

    @Test
    void hingesStayFixedAndBothLeavesSwingOutwardInEveryFacing() {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            for (boolean left : new boolean[]{false, true}) {
                var stack = new PoseStack();
                CabinetRenderer.pose(stack, front, left, 92);
                var pose = stack.last().pose();
                float x = front.getStepX(), z = front.getStepZ();
                var hinge = new Vector3f(.5f + 30*x/64, .5f, .5f + 30*z/64);
                var latch = new Vector3f(hinge);
                hinge.add(-z * (left ? 1 : -1) * 28.2f/64, 0, x * (left ? 1 : -1) * 28.2f/64);
                assertEquals(0, pose.transformPosition(new Vector3f(hinge)).distance(hinge), 1e-5);
                var tip = pose.transformPosition(latch);
                assertTrue((tip.x - .5f)*x + (tip.z - .5f)*z > .89);
            }
        }
    }
}

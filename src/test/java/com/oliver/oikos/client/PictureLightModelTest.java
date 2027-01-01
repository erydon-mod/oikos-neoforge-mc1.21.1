package com.oliver.oikos.client;

import net.minecraft.resources.ResourceLocation;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.PanellingBlock;
import com.oliver.oikos.PictureLightBlock;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import static com.oliver.oikos.client.BookshelfDoorPreviewTest.render;
import static com.oliver.oikos.client.BookshelfPreviewTest.*;
import static org.junit.jupiter.api.Assertions.*;

class PictureLightModelTest {
    private static final BlockPos POS = new BlockPos(-16, 70, 15);
    private static final String NAME = "georgian_picture_light";

    private static PictureLightModel wrap(OikosClient.Models models, TextureAtlasSprite[] atlas, BlockState lamp) {
        var id = lamp == null ? new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath("oikos", NAME), "inventory") : BlockModelShaper.stateToModelLocation(lamp);
        return assertInstanceOf(PictureLightModel.class, models.wrap(bake(NAME, Direction.NORTH, atlas[0]),
                id, null, texture -> switch (texture.texture().getPath()) {
                    case "block/cabinet/brass" -> atlas[0];
                    case "block/light/diffuser" -> atlas[1];
                    case "block/light/diffuser_lit" -> atlas[2];
                    default -> throw new AssertionError(texture);
                }));
    }

    @Test
    void onlyTheTwoRecessedCandleBulbsCanEmit() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var item = wrap(models, atlas, null);
            assertTrue(item.isVanillaAdapter());
            var icon = item.getQuads(null, null, null);
            assertSame(icon, item.getQuads(null, null, null));
            assertTrue(icon.size() > 100 && icon.size() < 240);
            for (boolean lit : new boolean[]{false, true}) {
                var lamp = Oikos.GEORGIAN_PICTURE_LIGHT.defaultBlockState().setValue(PictureLightBlock.LIT, lit);
                var model = wrap(models, atlas, lamp);
                assertTrue(SodiumTerrain.furniture(model));
                int[] faces = {0, 0};
                double[] belly = {0, 0}, tip = {0, 0};
                render(Map.of(POS, lamp), POS, model).forEach(q -> {
                    assertEquals(BlendMode.SOLID, q.material().blendMode());
                    assertEquals(1, q.faceNormal().length(), .015);
                    boolean glass = q.tag() == FurnitureMeshes.PALETTE;
                    assertEquals(glass && lit, q.material().emissive());
                    if (!glass) {
                        assertEquals(FurnitureMeshes.BRASS, q.tag());
                        return;
                    }
                    int side = q.x(0) < .5 ? 0 : 1;
                    faces[side]++;
                    for (int i = 0; i < 4; i++) {
                        // Glass stays above the lip and each bulb tapers away from a solid centre.
                        double offset = (q.x(i) * 64 - 32) * (side == 0 ? -1 : 1);
                        assertTrue(offset > 2.9 && offset < 15);
                        assertTrue(q.y(i) * 64 > 36 && q.y(i) * 64 < 39);
                        double radius = Math.hypot(q.y(i) * 64 - 37.54, q.z(i) * 64 - 33.5);
                        if (offset > 14) {
                            tip[side] = Math.max(tip[side], radius);
                            assertTrue(radius < .2);
                        } else {
                            belly[side] = Math.max(belly[side], radius);
                        }
                        if (lit) assertEquals(0xf000f0, q.lightmap(i));
                    }
                });
                assertEquals(faces[0], faces[1]);
                for (int side = 0; side < 2; side++) {
                    assertTrue(belly[side] > 1.3 && tip[side] > 0);
                }
                var quads = model.getQuads(lamp, null, null);
                int glassFaces = faces[0] + faces[1];
                assertEquals(glassFaces, quads.stream().filter(q -> q.getSprite() == atlas[lit ? 2 : 1]).count());
                assertEquals(quads.size() - glassFaces, quads.stream().filter(q -> q.getSprite() == atlas[0]).count());
            }
        });
    }

    @Test
    void mountingSkirtReachesTheCarvingAndTheBeamTracksTheOpeningOnBothRenderers() {
        withAtlas(atlas -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var sizes = new HashMap<String, Integer>();
            for (Direction front : Direction.Plane.HORIZONTAL) {
                var state = Oikos.GEORGIAN_PICTURE_LIGHT.defaultBlockState().setValue(PictureLightBlock.FACING, front);
                var model = wrap(models, atlas, state);
                for (var panel : Oikos.PANELLING) for (int layer = 1; layer <= 8; layer++) {
                    for (var growth : new Direction[]{front, front.getOpposite()}) {
                        var wall = panel.defaultBlockState().setValue(PanellingBlock.LAYERS, layer)
                                .setValue(PanellingBlock.FACING, growth);
                        var cells = Map.of(POS, state, POS.relative(front.getOpposite()), wall);
                        var world = (BlockAndTintGetter) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> cells.get(args[0]));
                        var source = PictureLightBlock.source(world, POS, state);
                        var baked = new ArrayList<BakedQuad>();
                        new SodiumTerrain(world, POS).render(() -> baked.addAll(model.getQuads(state, null, null)));
                        int[] count = {0};
                        double[] limits = {2, -2};
                        double[] glassBounds = {2, -2, 2, -2};
                        render(cells, POS, model).forEach(q -> {
                            var other = baked.get(count[0]++);
                            for (int i = 0; i < 4; i++) {
                                int base = i * other.getVertices().length / 4;
                                assertEquals(q.x(i), Float.intBitsToFloat(other.getVertices()[base]));
                                assertEquals(q.z(i), Float.intBitsToFloat(other.getVertices()[base + 2]));
                                double d = .5 + (q.x(i) - .5) * front.getStepX() + (q.z(i) - .5) * front.getStepZ();
                                limits[0] = Math.min(limits[0], d);
                                limits[1] = Math.max(limits[1], d);
                                if (q.tag() == FurnitureMeshes.PALETTE) {
                                    assertSame(atlas[2], other.getSprite());
                                    glassBounds[0] = Math.min(glassBounds[0], q.x(i));
                                    glassBounds[1] = Math.max(glassBounds[1], q.x(i));
                                    glassBounds[2] = Math.min(glassBounds[2], q.z(i));
                                    glassBounds[3] = Math.max(glassBounds[3], q.z(i));
                                }
                            }
                        });
                        // The two bulbs share one light source at the centre of the aperture.
                        assertEquals(source.x, POS.getX() + (glassBounds[0] + glassBounds[1]) / 2, .0001);
                        assertEquals(source.z, POS.getZ() + (glassBounds[2] + glassBounds[3]) / 2, .0001);
                        double inset = growth == front ? 1 - layer / 8.0 : 0;
                        assertEquals(34.5 / 64 - inset, limits[1], .0001);
                        assertTrue(limits[0] + inset <= -PanellingMeshes.woodRecess(8.2f, layer));
                        assertTrue(limits[0] + inset > -layer / 16.0);
                        assertEquals(count[0], baked.size());
                        assertEquals(sizes.computeIfAbsent(panel.style(), s -> count[0]), count[0]);
                    }
                }
            }
            assertEquals(3, sizes.values().stream().distinct().count());
        });
    }
}

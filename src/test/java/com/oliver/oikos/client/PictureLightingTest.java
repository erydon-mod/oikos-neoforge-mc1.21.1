package com.oliver.oikos.client;

import com.oliver.oikos.CeilingLightBlock;
import com.oliver.oikos.BlindBlock;
import com.oliver.oikos.BookshelfDoorBlock;
import com.oliver.oikos.PanelDoorBlock;
import com.oliver.oikos.DressingTableBlock;
import com.oliver.oikos.FourPosterBedBlock;
import com.oliver.oikos.LightFixture;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.PanellingBlock;
import com.oliver.oikos.PictureLightBlock;
import com.oliver.oikos.WoodLayerBlock;
import com.oliver.oikos.WineRackBlock;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.BlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
import static org.junit.jupiter.api.Assertions.*;

class PictureLightingTest {
    @BeforeAll
    static void prepare() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(ResourceLocation.fromNamespaceAndPath("oikos", "furniture"))) new Oikos().onInitialize();
    }

    @Test
    void adaptOnlyAnUnambiguousComplementaryLightingPassAndPreserveOtherMaterialHooks() {
        String source = """
                void DoLighting(inout vec4 color, vec3 playerPos, vec3 worldGeoNormal) {
                    vec3 blockLighting = lightmapXM * blocklightCol;
                    blockLighting *= 1.00;
                    vec3 finalDiffuse = ao * (blockLighting + ambient);
                    color.rgb *= finalDiffuse;
                    erydonMetalResponse(color);
                }
                """;
        for (String pass : List.of("gbuffers_terrain", "gbuffers_entities", "gbuffers_block")) {
            String out = PictureLightShader.adapt(pass, source, null);
            assertTrue(out.contains("float oikosPictureWash("));
            assertFalse(out.contains("OIKOS_DIRECTIONAL"));
            assertFalse(out.contains("OIKOS_WAX"));
            assertFalse(out.contains("oikosWaxBounds"));
            String terrain = PictureLightShader.adapt(pass, "in vec2 texCoord;\n" + source, null);
            assertEquals(pass.equals("gbuffers_terrain"), terrain.contains("greaterThan(texCoord, oikosWaxBounds.xy)"));
            assertTrue(terrain.indexOf("if (wax) return") < terrain.indexOf("float cosine ="));
            assertTrue(out.contains("erydonMetalResponse(color)"));
            assertEquals(1, out.split("uniform sampler2D oikosLightGrid").length - 1);
            assertEquals(1, out.split("uniform vec4 oikosLightView").length - 1);
            assertTrue(out.contains("dot(optics, oikosCandleChange)"));
            assertEquals(1, out.split("uniform float oikosIntensity").length - 1);
            assertTrue(out.contains("oikosLightAt(playerPos, worldGeoNormal, worldGeoNormal)"));
            assertTrue(out.indexOf("blockLighting +=") < out.indexOf("blockLighting *="));
            assertSame(out, PictureLightShader.adapt(pass, out, null));
            var held = source.replace("blockLighting *= 1.00;", "blockLighting *= 0.5;\nblockLighting *= 1.00;");
            String both = PictureLightShader.adapt(pass, held, null);
            assertTrue(both.indexOf("blockLighting *=") < both.indexOf("blockLighting +="));
            assertTrue(both.indexOf("blockLighting +=") < both.lastIndexOf("blockLighting *="));
            for (String unsupported : List.of(source + source, source.replace("worldGeoNormal", "n"),
                    source.replace("blockLighting *=", "ambient *="), source.replace("finalDiffuse", "diffuse"))) {
                assertSame(unsupported, PictureLightShader.adapt(pass, unsupported, null));
            }
        }
        assertSame(source, PictureLightShader.adapt("shadow", source, null));
        assertNull(PictureLightShader.adapt("gbuffers_terrain", null, null));
    }

    @Test
    void mappedNormalsOnlyAffectTheReceivingAngleInPassesWithTheRequiredInputs() {
        var source = """
                uniform mat4 gbufferModelViewInverse;
                void DoLighting(inout vec4 color, vec3 playerPos, vec3 normalM, vec3 worldGeoNormal) {
                    vec3 blockLighting = lightmapXM * blocklightCol;
                    blockLighting *= 1.00;
                    vec3 finalDiffuse = ao * (blockLighting + ambient);
                    color.rgb *= finalDiffuse;
                }
                """;
        String projected = "oikosLightAt(playerPos, worldGeoNormal, mat3(gbufferModelViewInverse) * normalM)";
        var result = PictureLightShader.adapt("gbuffers_terrain", source, null);
        assertTrue(result.contains(projected));
        assertTrue(result.contains("!wax && dot(surfaceNormal, ray) >= 0.0"));
        assertTrue(result.contains("dot(shadedNormal, -normalize(ray))"));
        assertTrue(result.contains("smoothstep(0.5 * reach, reach, drop)"));
        assertTrue(result.contains("smoothstep(0.12, 1.0, range2 / reach2)"));
        assertTrue(result.contains("oikosCandleFade(range2, reach * reach)"));
        assertTrue(result.contains("beam *= oikosCandleFade(range2, reach2)"));
        assertTrue(result.contains("candleEnergy += light * light;"));
        assertTrue(result.contains("candleEnergy += value * value;"));
        assertTrue(result.contains("return mix(soft, beam * cosine,"));
        assertTrue(result.contains("if (wax) return 0.34 * beam;"));
        assertTrue(result.indexOf("if (wax) return") < result.indexOf("candleEnergy += light * light;"));
        assertTrue(result.contains("min(wash + sqrt(candleEnergy), 3.5) * (1.5 * oikosIntensity)"));
        for (var fallback : List.of(source.replace("normalM", "normal"), source.replace("gbufferModelViewInverse", "m"))) {
            assertFalse(PictureLightShader.adapt("gbuffers_terrain", fallback, null).contains(projected));
        }
    }

    @Test
    void anInsetApertureDoesNotOccludeItselfButAShelfCastsAShadow() {
        BlockPos panelPos = new BlockPos(16907133, -38, -17009012);
        for (Direction front : Direction.Plane.HORIZONTAL) {
            for (int depth = 1; depth <= 8; depth++) {
                var world = new Scene();
                var panel = Oikos.PANELLING.get(0).defaultBlockState().setValue(FACING, front).setValue(PanellingBlock.LAYERS, depth);
                var light = Oikos.GEORGIAN_PICTURE_LIGHT.defaultBlockState().setValue(FACING, front);
                var pos = panelPos.relative(front);
                for (int y = 0; y < 4; y++) world.blocks.put(panelPos.below(y), panel);
                world.blocks.put(pos, light);
                Vec3 origin = PictureLightBlock.source(world, pos, light);
                var data = PictureLighting.volume(world, origin, front, LightFixture.GEORGIAN_PICTURE);
                assertEquals(front.get2DDataValue() + 1, (int) data.m03());
                float recess = 2 * (data.m03() % 1) - 30.5f/64;
                assertTrue(recess >= PanellingMeshes.woodRecess(8.2f, depth));
                assertTrue(recess <= depth / 16f, "wash must stop at the panel midplane");
                assertEquals(0, data.m10(), "the mount is behind the wash");
                BlockPos shelf = BlockPos.containing(origin).below();
                world.blocks.put(shelf, Blocks.OAK_SLAB.defaultBlockState());
                var shadow = PictureLighting.volume(world, origin, front, LightFixture.GEORGIAN_PICTURE);
                assertNotEquals(0, shadow.m10());
                double top = shadowMax(shadow.m20());
                assertEquals(shelf.getY() + .5, origin.y + top, 1e-7);
                world.blocks.put(shelf, Blocks.GLASS.defaultBlockState());
                assertEquals(0, PictureLighting.volume(world, origin, front, LightFixture.GEORGIAN_PICTURE).m10());
            }
        }
    }

    @Test
    void onlyOneEmitterPerPendantEvenWhenTheWholeChainIsLit() {
        assertFalse(PictureLighting.lit(Blocks.AIR.defaultBlockState()));
        for (var light : Oikos.LIGHTS) {
            for (var state : light.getStateDefinition().getPossibleStates()) {
                boolean emitter = !light.fixture().pendant() || switch (state.getValue(CeilingLightBlock.PART)) {
                    case SINGLE, BOTTOM -> true;
                    case TOP, ROD -> false;
                };
                assertEquals(emitter && state.getValue(PictureLightBlock.LIT), PictureLighting.lit(state), state::toString);
            }
        }
    }

    @Test
    void onlyCandlesAndDiffusersReachBothSidesOfTheAperture() {
        BlockPos pos = new BlockPos(0, 70, 0);
        for (var light : Oikos.LIGHTS) {
            var f = light.fixture();
            var params = PictureLighting.profile(f);
            boolean radial = switch (f) {
                case GOTHIC_DESK, GOTHIC_WALL, GOTHIC_PENDANT -> true;
                default -> false;
            };
            boolean diffuser = f == LightFixture.GEORGIAN_WALL || f == LightFixture.GEORGIAN_PENDANT
                    || f == LightFixture.GEORGIAN_FLUSH || f == LightFixture.MODERN_FLUSH || f == LightFixture.GEORGIAN_TABLE
                    || f == LightFixture.GOTHIC_TABLE || f == LightFixture.MODERN_TABLE;
            assertEquals(diffuser, PictureLighting.optics(f).y > 0, f.id);
            assertEquals(diffuser || f.spotlight(), PictureLighting.optics(f).z > 0, f.id);
            boolean up = f == LightFixture.GEORGIAN_WALL || f == LightFixture.GEORGIAN_PENDANT;
            assertEquals(radial, params.w < 0, f.id);
            assertEquals(radial || up, params.y > 0, f.id);
            assertTrue(params.z > 0 && params.isFinite());
            var world = new Scene();
            var state = light.defaultBlockState();
            if (state.hasProperty(FACING)) state = state.setValue(FACING, Direction.SOUTH);
            var origin = PictureLightBlock.source(world, pos, state);
            for (int dy : new int[]{-1, 1}) {
                world.blocks.clear();
                world.blocks.put(pos.offset(0, dy, 0), Blocks.STONE.defaultBlockState());
                var m = PictureLighting.volume(world, origin, Direction.SOUTH, f);
                assertEquals(radial || diffuser || (dy > 0) == up, m.m10() != 0, f.id + " " + dy);
            }
        }
        assertEquals(0, PictureLighting.profile(LightFixture.GOTHIC_DESK).x);
        assertEquals(11 / 64f, PictureLighting.profile(LightFixture.GOTHIC_WALL).x);
        assertEquals(31.92f / 64f, PictureLighting.profile(LightFixture.GOTHIC_PENDANT).x);
    }

    @Test
    void switchedWineRacksLightTheirOwnHalfBlockWithTheDoorsOpenOrClosed() {
        var pos = new BlockPos(4916, 59, 3675);
        var grid = new LightGrid();
        var corner = pos.offset(-40, -40, -40);
        var scene = new Scene() {
            @Override public BlockState getBlockState(BlockPos p) {
                throw new AssertionError("Rack lighting must not sample itself or neighbouring blocks");
            }
        };
        assertEquals(3, Oikos.WINE_RACKS.size());
        for (var rack : Oikos.WINE_RACKS.values()) for (var state : rack.getStateDefinition().getPossibleStates()) {
            boolean on = state.getValue(WineRackBlock.LIT);
            assertEquals(on, PictureLighting.lit(state));
            assertEquals(on ? 12 : 0, state.getLightEmission());
            if (!on) continue;
            var front = state.getValue(FACING);
            var lamp = PictureLighting.describe(scene, pos, state);
            assertEquals(Vec3.atBottomCenterOf(pos).add(0, 60d / 64, 0).relative(front, -2.5 / 64), lamp.origin());
            assertEquals(state.getCollisionShape(scene, pos).bounds().move(pos), lamp.bounds());
            assertEquals(1, lamp.texels());
            assertTrue(lamp.strip());
            grid.pack(List.of(lamp), corner);
            int p = 32 * 32 * 32 * 4;
            var data = grid.pixels();
            assertEquals(lamp.origin().x - corner.getX(), data.get(p));
            assertEquals(lamp.origin().y - corner.getY(), data.get(p+1));
            assertEquals(lamp.origin().z - corner.getZ(), data.get(p+2));
            assertEquals(-1 - front.get2DDataValue(), data.get(p+3));
        }
    }

    @Test
    void stackingStripsDoesNotOverwriteTheNextSpotlightOrLeaveAnUnlitRowInTheGrid() {
        var scene = new Scene();
        var pos = BlockPos.ZERO;
        var rack = Oikos.WINE_RACKS.get("ebony_wine_rack").defaultBlockState()
                .setValue(FACING, Direction.SOUTH).setValue(WineRackBlock.LIT, true);
        var spot = Oikos.LIGHTS.stream().filter(b -> b.fixture().spotlight()).findFirst().orElseThrow();
        var first = PictureLighting.describe(scene, pos, rack);
        var second = PictureLighting.describe(scene, pos.above(), rack);
        var downlight = PictureLighting.describe(scene, pos.above(5), spot.defaultBlockState());
        var grid = new LightGrid();
        grid.pack(List.of(first, second, downlight), pos);
        var pixels = grid.pixels();
        int records = 32 * 32 * 32;
        int list = (int) pixels.get(0) * 4;
        assertEquals(3, pixels.get(1));
        for (int n = 0; n < 3; n++) assertEquals(records + n, pixels.get(list + n));
        assertEquals(4 * (records + 8), list);
        assertEquals(-8f, pixels.get((records + 2) * 4 + 5));
        assertEquals(1.7f, pixels.get((records + 2) * 4 + 22));
        grid.pack(List.of(downlight), pos);
        assertEquals(1, grid.pixels().get(1));
        assertEquals(-8f, grid.pixels().get(records * 4 + 5));
        grid.pack(List.of(), pos);
        assertEquals(0, grid.pixels().get(1));
    }

    @Test
    void spotlightConeAndGridFollowTheUndersideAcrossAllFinishesAndLayerHeights() {
        var pos = new BlockPos(-23000000, 63, 23000000);
        var grid = new LightGrid();
        var layer = Oikos.POLISHED.get("oak_polished_layer").defaultBlockState().setValue(WoodLayerBlock.TOP, true);
        int finishes = 0;
        for (var block : Oikos.LIGHTS) {
            var fixture = block.fixture();
            if (!fixture.spotlight()) continue;
            finishes++;
            var state = block.defaultBlockState();
            assertFalse(state.hasProperty(FACING));
            assertFalse(state.hasProperty(PictureLightBlock.SIZE));
            for (int n = 1; n <= 8; n++) {
                var scene = new Scene();
                scene.blocks.put(pos, state);
                scene.blocks.put(pos.above(), layer.setValue(WoodLayerBlock.LAYERS, n));
                var lamp = PictureLighting.describe(scene, pos, state);
                var origin = lamp.origin();
                assertEquals(pos.getX() + .5, origin.x);
                assertEquals(pos.getZ() + .5, origin.z);
                assertEquals(pos.getY() + fixture.sourceY/64 + (8-n)/8d, origin.y, 1e-7);
                assertEquals(0, lamp.cone().x);
                double reach = 8;
                assertEquals(-reach, lamp.cone().y);
                assertEquals(1 / Math.tan(Math.toRadians(10)), lamp.cone().z, 1e-6);
                assertEquals(lamp.cone().z, lamp.cone().w);
                assertEquals(0, lamp.optics().x);
                assertEquals(0, lamp.optics().y);
                assertEquals(1.7f, lamp.optics().z);
                assertEquals(0, lamp.optics().w);
                assertEquals(origin.y, lamp.bounds().maxY);
                assertEquals(origin.y - reach, lamp.bounds().minY);
                assertTrue(lamp.affectedBy(pos.above()));
                assertEquals(0, lamp.data().m10(), "a reverse layer must not shadow its own spotlight");
                assertEquals(6, lamp.texels());
                grid.pack(List.of(lamp), pos.offset(-40, -40, -40));
                int first = 32 * 32 * 32 * 4;
                assertEquals(origin.y - pos.getY() + 40, grid.pixels().get(first + 1), 1e-5);
                assertEquals(-reach, grid.pixels().get(first + 5));
                assertEquals(1.7f, grid.pixels().get(first + 22));

                // On a full ceiling, the last receiver can lie eight cells down.
                var far = BlockPos.containing(origin.add(0, -reach, 0));
                scene.blocks.put(far, Blocks.STONE.defaultBlockState());
                assertTrue(lamp.affectedBy(far));
                assertFalse(lamp.affectedBy(pos.below(9)));
                var shadow = PictureLighting.describe(scene, pos, state);
                assertNotEquals(0, shadow.data().m10());
                assertEquals(PictureLighting.pack(-reach, far.getY() + 1 - origin.y), shadow.data().m20());
            }
        }
        assertEquals(4, finishes);
    }

    @Test
    void recessedSpotlightSkipsTheSupportAndCellsOutsideTheBeamButFindsAShelf() {
        var fixture = LightFixture.BRASS_SPOTLIGHT;
        var origin = new Vec3(.5, 1.96, .5);
        var scene = new Scene() {
            @Override public BlockState getBlockState(BlockPos pos) {
                assertTrue(pos.getY() < 1, "do not trace the cover containing the lens");
                // One adjacent cell can own a projecting spiral tread. The next cannot.
                assertFalse(pos.getY() == 0 && Math.abs(pos.getX()) >= 2, "avoid irrelevant lookups");
                return super.getBlockState(pos);
            }
        };
        scene.blocks.put(BlockPos.ZERO.above(), Blocks.STONE.defaultBlockState());
        scene.blocks.put(BlockPos.ZERO.east(), Blocks.STONE.defaultBlockState());
        assertEquals(0, PictureLighting.volume(scene, origin, Direction.NORTH, fixture).m10());
        scene.blocks.put(BlockPos.ZERO, Blocks.OAK_SLAB.defaultBlockState());
        assertNotEquals(0, PictureLighting.volume(scene, origin, Direction.NORTH, fixture).m10());
    }

    @Test
    void deskApertureAndShaderHeadingTurnTogetherOnAllEightBearings() {
        var pos = new BlockPos(3, 80, 5);
        var scene = new Scene();
        var grid = new LightGrid();
        for (var block : Oikos.LIGHTS) {
            if (!block.fixture().deskLamp()) continue;
            for (var state : block.getStateDefinition().getPossibleStates()) {
                var lamp = PictureLighting.describe(scene, pos, state);
                int heading = 2 * state.getValue(FACING).get2DDataValue() + (state.getValue(PictureLightBlock.DIAGONAL) ? 1 : 0);
                double yaw = Math.PI * heading / 4;
                double reach = PictureLightBlock.sourceDepth(state) - .5;
                assertEquals(pos.getX() + .5 - reach * Math.sin(yaw), lamp.origin().x, 1e-8);
                assertEquals(pos.getZ() + .5 + reach * Math.cos(yaw), lamp.origin().z, 1e-8);
                grid.pack(List.of(lamp), pos.offset(-40, -40, -40));
                assertEquals(9 + heading * .5f, grid.pixels().get(32 * 32 * 32 * 4 + 3) % 16);
            }
        }
    }

    @Test
    void allWallLightsClearTheirMountsEvenAtTheWorldBorder() {
        var pos = new BlockPos(-23000000, 70, 23000000);
        for (var light : Oikos.LIGHTS) {
            var f = light.fixture();
            if (f.mount != LightFixture.Mount.WALL) continue;
            for (var front : Direction.Plane.HORIZONTAL) for (int depth = 1; depth <= 8; depth++) {
                var world = new Scene();
                var panel = Oikos.PANELLING.get(0).defaultBlockState().setValue(FACING, front).setValue(PanellingBlock.LAYERS, depth);
                var state = light.defaultBlockState().setValue(FACING, front);
                for (int i = -3; i <= 3; i++) world.blocks.put(pos.relative(front.getOpposite()).above(i), panel);
                var origin = PictureLightBlock.source(world, pos, state);
                var m = PictureLighting.volume(world, origin, front, f);
                assertEquals(0, m.m10(), f.id);
                assertEquals(front.get2DDataValue(), ((int) m.m03() - 1) % 4);
            }
        }
    }

    @Test
    void allOffsetsKeepTheWallPlaneAndAimingAxisAligned() {
        var world = new Scene();
        var pos = new BlockPos(-120, 43, 57);
        for (var light : Oikos.LIGHTS) {
            if (!light.wallMounted()) continue;
            for (var state : light.getStateDefinition().getPossibleStates()) {
                var lamp = PictureLighting.describe(world, pos, state);
                var front = state.getValue(FACING);
                float tag = lamp.data().m03();
                assertEquals(front.get2DDataValue(), ((int) tag - 1) % 4);
                assertEquals(PictureLightBlock.sourceDepth(state), 2 * (tag % 1), 1e-6);
                assertEquals(PictureLightBlock.source(world, pos, state), lamp.origin());
                assertTrue(lamp.bounds().contains(lamp.origin()) || lamp.cone().y < 0);
                if (light.fixture().picture()) {
                    double depth = (state.getValue(PictureLightBlock.EXTENDED) ? 55 : light.fixture().sourceDepth) / 64.;
                    assertWallWash(lamp, front, depth);
                    var mount = Vec3.atCenterOf(pos).relative(front, -.5 - state.getValue(PictureLightBlock.OFFSET) / 8.);
                    var back = lamp.origin().relative(front, -depth);
                    assertEquals(mount.x, back.x, 1e-6);
                    assertEquals(mount.z, back.z, 1e-6);
                } else {
                    assertTrue(tag >= 5, "only picture lights should use the wall wash");
                }
            }
        }
    }

    private static void assertWallWash(PictureLighting.Lamp lamp, Direction front, double depth) {
        // The shader selects the wash for tags 1-4 and clips at twice the fraction.
        assertEquals(front.get2DDataValue() + 1 + depth * .5, lamp.data().m03(), 1e-6);
        var below = lamp.origin().add(0, -1, 0);
        assertTrue(lamp.bounds().contains(below.relative(front, -depth + .001)));
        assertFalse(lamp.bounds().contains(below.relative(front, -depth - .001)));
        assertFalse(lamp.bounds().contains(below.relative(front, .001)), "no outward throw beyond the shade");
    }

    @Test
    void bothPictureLightsReachTheRecessInEveryPanelThickness() {
        var world = new Scene();
        var pos = BlockPos.ZERO;
        for (var block : Oikos.LIGHTS) {
            if (!block.fixture().picture()) continue;
            for (var front : Direction.Plane.HORIZONTAL) for (int layers = 1; layers <= 8; layers++) {
                var panel = Oikos.PANELLING.get(0).defaultBlockState().setValue(FACING, front).setValue(PanellingBlock.LAYERS, layers);
                world.blocks.put(pos.relative(front.getOpposite()), panel);
                for (boolean extended : new boolean[]{false, true}) {
                    var state = block.defaultBlockState().setValue(FACING, front).setValue(PictureLightBlock.EXTENDED, extended);
                    var lamp = PictureLighting.describe(world, pos, state);
                    double recess = Math.min(8.5, 4 * layers) / 64;
                    assertWallWash(lamp, front, PictureLightBlock.sourceDepth(state) + recess);
                    assertEquals(0, lamp.data().m10(), "the supporting panel must not shadow the wash");
                }
                world.blocks.clear();
            }
        }
    }

    @Test
    void nicheCentreHasNoJambsAndSculptureReceiversKeepAnOpaqueCore() {
        var cell = new AABB(BlockPos.ZERO);
        var boxes = new java.util.ArrayList<AABB>();
        for (var front : Direction.Plane.HORIZONTAL) {
            boxes.clear();
            PictureLighting.alcoveShadows(cell, front, "triple_center", "middle", boxes, cell, Vec3.ZERO);
            assertEquals(1, boxes.size());
            boxes.clear();
            PictureLighting.alcoveShadows(cell, front, "single", "top", boxes, cell, Vec3.ZERO);
            assertEquals(4, boxes.size());
            var aperture = cell.getCenter().relative(front, .34);
            var lining = cell.getCenter().relative(front, -.087);
            for (var box : boxes) assertTrue(box.clip(aperture, lining).isEmpty());
            assertTrue(boxes.get(0).clip(aperture, cell.getCenter().relative(front, -.5)).isPresent());
        }
        assertTrue(PictureLighting.isSculpture(ResourceLocation.fromNamespaceAndPath("daedalon", "calacattum_hermes_bust")));
        assertFalse(PictureLighting.isSculpture(ResourceLocation.fromNamespaceAndPath("daedalon", "calacattum_bathron_plinth")));
        assertFalse(PictureLighting.isSculpture(ResourceLocation.fromNamespaceAndPath("other", "marble_bust")));
        var core = PictureLighting.sculptureCore(cell);
        assertTrue(core.contains(.5, .5, .5));
        assertFalse(core.contains(.5, .7, .9));
    }

    @Test
    void bedroomLightPassesBetweenPostsAndUnderTheDressingTableButStopsAtTheBronzeCube() {
        var scene = new Scene();
        var pos = BlockPos.ZERO;
        for (var piece : Oikos.BEDROOM) {
            BlockState state;
            if (piece instanceof DressingTableBlock table) state = table.defaultBlockState();
            else if (piece instanceof FourPosterBedBlock bed) state = bed.defaultBlockState();
            else continue;
            scene.blocks.put(pos, state);
            // Clip the shadow query to a narrow strip of air above the bed
            // or in front of the chair. Both strips lie inside the overall outline.
            double y = piece instanceof FourPosterBedBlock ? .8 : .3;
            var air = new AABB(.4, y, .4, .6, y + .1, .6);
            assertTrue(state.getShape(scene, pos).bounds().intersects(air));
            assertEquals(0, PictureLighting.shadows(scene, Vec3.ZERO, Direction.SOUTH,
                    LightFixture.GEORGIAN_TABLE, air, .5).data().m10());
        }
        var cube = Oikos.LIGHTS.stream().filter(b -> b.fixture() == LightFixture.MODERN_TABLE)
                .findFirst().orElseThrow().defaultBlockState();
        scene.blocks.put(pos.below(), Blocks.OAK_SLAB.defaultBlockState());
        for (var state : List.of(cube, cube.cycle(PictureLightBlock.LIT).cycle(PictureLightBlock.SHADE))) {
            scene.blocks.put(pos, state);
            var data = PictureLighting.describe(scene, pos, state).data();
            assertEquals(PictureLighting.pack(-7.81/64, 7.81/64), data.m10());
            assertEquals(PictureLighting.pack((.57 - 28.94)/64, (16.19 - 28.94)/64), data.m20());
            assertEquals(data.m10(), data.m30());
        }
    }

    @Test
    void anEntireCeilingCountsAsOneBlockerAndLeavesRoomForAShelf() {
        var scene = new Scene();
        for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) {
            scene.blocks.put(new BlockPos(i, 2, j), Blocks.STONE.defaultBlockState());
        }
        var source = new Vec3(.5, .5, .5);
        var f = LightFixture.GOTHIC_PENDANT;
        var data = PictureLighting.volume(scene, source, Direction.WEST, f);
        assertNotEquals(0, data.m10());
        assertEquals(0, data.m11());
        scene.blocks.put(new BlockPos(0, -1, 0), Blocks.OAK_SLAB.defaultBlockState());
        data = PictureLighting.volume(scene, source, Direction.WEST, f);
        assertNotEquals(0, data.m11());
        assertEquals(0, data.m12());
    }

    @Test
    void uplightersReachTheCarvingButStopAtTheSolidCeilingDeck() {
        var scene = new Scene();
        var volume = new AABB(-2,-1,-2,3,2,3);
        for (var coffer : Oikos.COFFERS) {
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                scene.blocks.put(new BlockPos(x, 0, z), coffer.defaultBlockState());
            }
            var data = PictureLighting.shadows(scene, Vec3.ZERO, Direction.NORTH,
                    LightFixture.GEORGIAN_PENDANT, volume, .5).data();
            assertEquals(PictureLighting.pack(3.0 / 16, 1), data.m20());
            assertEquals(0, data.m21(), "the nine coffers share one solid deck");
        }
    }

    @Test
    void cabinetReliefReceivesLightWhileTheBackStillBlocksIt() {
        var scene = new Scene();
        var volume = new AABB(-1,-1,-1,2,2,2);
        for (var cabinet : Oikos.CABINETS) for (var front : Direction.Plane.HORIZONTAL) {
            var state = cabinet.defaultBlockState().setValue(FACING, front);
            scene.blocks.put(BlockPos.ZERO, state);
            var data = PictureLighting.shadows(scene, Vec3.ZERO, Direction.NORTH,
                    LightFixture.GOTHIC_DESK, volume, .5).data();
            float packed = front.getAxis() == Direction.Axis.X ? data.m10() : data.m30();
            double remaining = cabinet.style().equals("glazed") ? .0625 : .8125;
            assertEquals(front.getAxisDirection() == Direction.AxisDirection.POSITIVE
                    ? PictureLighting.pack(0, remaining) : PictureLighting.pack(1 - remaining, 1), packed);
        }
    }

    @Test
    void theEndBoardClosesDiagonalGapsBetweenDeepAndShallowBookcases() {
        var shelf = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("oikos", "oak_leather_bookshelf"));
        var door = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("oikos", "oak_leather_bookshelf_door"));
        var volume = new AABB(-2, -2, -2, 2, 2, 2);
        for (var front : Direction.Plane.HORIZONTAL) {
            for (var side : List.of(front.getClockWise(), front.getCounterClockWise(), Direction.UP, Direction.DOWN)) {
                var scene = new Scene();
                scene.blocks.put(BlockPos.ZERO, shelf.defaultBlockState().setValue(FACING, front));
                scene.blocks.put(BlockPos.ZERO.relative(side), door.defaultBlockState().setValue(FACING, front));
                var data = PictureLighting.shadows(scene, Vec3.ZERO, front,
                        LightFixture.GOTHIC_WALL, volume, .25).data();
                int across = side.getStepY() != 0 ? 2 : side.getStepX() != 0 ? 1 : 3;
                int depth = front.getStepX() != 0 ? 1 : 3;
                float edge = side.getAxisDirection() == Direction.AxisDirection.POSITIVE
                        ? PictureLighting.pack(61.0 / 64, 1) : PictureLighting.pack(0, 3.0 / 64);
                boolean sealed = false;
                for (int i = 0; i < 4; i++) {
                    if (data.get(across, i) == edge && data.get(depth, i) == PictureLighting.pack(0, 1)) sealed = true;
                }
                assertTrue(sealed, front + " shelf against a door on the " + side);
            }
        }
    }

    @Test
    void aHiddenBookcaseStillShadowsTheRoomBehindEightNearerPosts() {
        var scene = new Scene();
        var post = Oikos.POLISHED.get("oak_polished_slice_vertical").defaultBlockState();
        for (int x=-1; x<=1; x++) for (int z=-1; z<=1; z++) {
            if (x!=0 || z!=0) scene.blocks.put(new BlockPos(x,0,z), post);
        }
        var door = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("oikos","oak_leather_bookshelf_door"));
        scene.blocks.put(new BlockPos(0,0,3), door.defaultBlockState().setValue(FACING, Direction.NORTH));
        var volume = new AABB(-2,0,-2,2,1,3.75);
        var shadows = PictureLighting.shadows(scene, Vec3.ZERO, Direction.SOUTH,
                LightFixture.GOTHIC_PENDANT, volume, .5);
        assertEquals(24, shadows.extra().length);
        assertEquals(PictureLighting.pack(3+13.5/64, 3+15.25/64), shadows.extra()[20]);
        assertEquals(0, shadows.extra()[21]);
    }

    @Test
    void flushLightsReachTheCeilingAndNearbyWallsAndRetainTheDownwardBeam() {
        for (var block : Oikos.LIGHTS) {
            var f = block.fixture();
            if (f != LightFixture.MODERN_FLUSH && f != LightFixture.GEORGIAN_FLUSH) continue;
            var state = block.defaultBlockState();
            for (boolean large : new boolean[]{false, true}) {
                if (large) state = state.cycle(PictureLightBlock.SIZE);
                var scene = new Scene();
                scene.blocks.put(BlockPos.ZERO.above(), Blocks.STONE.defaultBlockState());
                var lamp = PictureLighting.describe(scene, BlockPos.ZERO, state);
                assertEquals(-8, lamp.cone().y);
                assertEquals(1 / (f.spread * (large ? 1.1 : 1)), lamp.cone().z, 1e-6);
                assertEquals(large ? 3.25 : 2.6, lamp.optics().y, 1e-6);
                assertEquals(large ? .81 : .6, lamp.optics().z, 1e-6);
                assertTrue(lamp.bounds().contains(2.5, 1, .5));
                assertTrue(lamp.bounds().contains(.5, lamp.origin().y - 7.99, .5));
                assertEquals(1 - lamp.origin().y, shadowMin(lamp.data().m20()), 1d / 256);
                scene.blocks.put(BlockPos.ZERO.above(), Oikos.COFFERS.get(0).defaultBlockState());
                var fitted = PictureLighting.describe(scene, BlockPos.ZERO, state);
                double deck = 1 + 3d / 16;
                assertEquals(large ? 0 : 3d/16, fitted.origin().y - lamp.origin().y, 1e-6);
                assertEquals(deck - fitted.origin().y, shadowMin(fitted.data().m20()), 1d / 256);
                assertTrue(fitted.bounds().contains(2.5, deck, .5));
            }
        }
    }

    @Test
    void electricLightsShareTheSpotlightReachAndKeepTheirDirectionAndSpread() {
        var world = new Scene();
        for (var light : Oikos.LIGHTS) {
            if (light.fixture().flames != null) continue;
            var state = light.defaultBlockState();
            var a = PictureLighting.describe(world, BlockPos.ZERO, state);
            assertEquals(8f, Math.abs(a.cone().y), state::toString);
            assertEquals(8, a.cone().y > 0 ? a.bounds().maxY - a.origin().y : a.origin().y - a.bounds().minY, 1e-6);
            if (light.fixture().spotlight()) continue;
            var b = PictureLighting.describe(world, BlockPos.ZERO, state.cycle(PictureLightBlock.SIZE));
            assertEquals(a.cone().y, b.cone().y, state::toString);
            assertTrue(b.cone().z < a.cone().z);
            assertEquals(a.optics().y > 0, b.optics().y > 0);
            if (light.fixture().picture()) {
                assertTrue(a.optics().x > 0);
                assertEquals(2 * a.optics().x, b.optics().x);
                assertEquals(0, b.optics().y);
            }
        }
    }

    @Test
    void castCandleLightAveragesTheVisibleFlamePhasesWithinOneGridRecord() {
        var world = new Scene();
        for (var light : Oikos.LIGHTS) {
            if (light.fixture().flames == null) continue;
            var property = PictureLightBlock.sizeProperty(light.fixture());
            for (var size : property.getPossibleValues()) {
                var state = light.defaultBlockState().setValue(property, size);
                var lamp = PictureLighting.describe(world, BlockPos.ZERO, state);
                int count = light.fixture().pendant() ? 4 : PictureLightBlock.grand(state) ? 7 : PictureLightBlock.large(state) ? 3
                        : light.fixture() == LightFixture.GOTHIC_DESK ? 1 : 2;
                for (int i = 0; i < 4; i++) {
                    int wicks = count / 4 + (i < count % 4 ? 1 : 0);
                    assertEquals((float) wicks / count, lamp.optics().get(i));
                }
                assertEquals(6, lamp.texels());
                float min = 1, max = -1;
                for (int tick = 0; tick < 128; ++tick) {
                    float delta = lamp.optics().dot(CandleFlicker.at(tick));
                    min = Math.min(min, delta);
                    max = Math.max(max, delta);
                }
                assertTrue(min < 0 && min > -.10f && max > 0 && max < .04f);
            }
        }
    }

    @Test
    void woodAlcovesReceiveTheWashOnTheirLiningAndDoNotFillTheOpening() {
        var world = new Scene();
        var wall = BlockPos.ZERO;
        for (var front : Direction.Plane.HORIZONTAL) {
            var niche = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("oikos", "walnut_georgian_alcove"))
                    .defaultBlockState().setValue(FACING, front);
            world.blocks.put(wall, niche);
            var pos = wall.relative(front);
            for (var block : Oikos.LIGHTS) {
                if (!block.fixture().picture()) continue;
                for (int offset : new int[]{0, 4, 7}) for (boolean extended : new boolean[]{false, true}) {
                    var state = block.defaultBlockState().setValue(FACING, front).setValue(PictureLightBlock.OFFSET, offset)
                            .setValue(PictureLightBlock.EXTENDED, extended);
                    var light = PictureLighting.describe(world, pos, state);
                    double back = PictureLightBlock.sourceDepth(state) + 14 / 16. - offset / 8.;
                    assertWallWash(light, front, back);
                    var empty = new AABB(.45, .3, .45, .55, .5, .55);
                    var shadow = PictureLighting.shadows(world, light.origin(), front, block.fixture(), empty, back);
                    assertEquals(0, shadow.data().m10());
                }
            }
        }
    }

    @Test
    void closedPanelShadowsFollowTheFullRangeOfOffsets() {
        var world = new Scene();
        var origin = new Vec3(.5, .5, .5);
        var bounds = new AABB(-2,0,-2, 3,1,3);
        for (var state : Oikos.PANEL_DOORS.get(0).getStateDefinition().getPossibleStates()) {
            if (BookshelfDoorBlock.isOpen(state)) continue;
            world.blocks.put(BlockPos.ZERO, state);
            var slab = PanelDoorBlock.closed(state).bounds().move(-.5, -.5, -.5);
            var shadows = PictureLighting.shadows(world, origin, Direction.NORTH,
                    LightFixture.GOTHIC_PENDANT, bounds, .5);
            var axis = state.getValue(FACING).getAxis();
            boolean x = axis == Direction.Axis.X;
            float packed = x ? shadows.data().m10() : shadows.data().m30();
            double near = shadowMin(packed);
            double far = shadowMax(packed);
            assertTrue(near < far, "Keep a solid core");
            assertTrue(near > slab.min(axis) + 3.2/64, "Light reaches the deepest bead");
            assertTrue(far < slab.max(axis) - 3.2/64, "Light reaches the opposite bead");
            assertEquals(PictureLighting.pack(-.5,.5), x ? shadows.data().m30() : shadows.data().m10());
            assertEquals(PictureLighting.pack(-.5,.5), shadows.data().m20());
        }
    }

    @Test
    void panellingCastsShadowsOnlyWhereThereIsTimber() {
        var world = new Scene();
        var base = Oikos.PANELLING.get(0).defaultBlockState();
        var centre = Vec3.atCenterOf(BlockPos.ZERO);
        for (int mask = 1; mask < 64; mask++) {
            var panel = PanellingBlock.withFaces(base, mask);
            world.blocks.put(BlockPos.ZERO, panel);
            assertFalse(shaded(world, centre));
            for (var side : Direction.values()) {
                assertEquals((mask & PanellingBlock.bit(side)) != 0, shaded(world, centre.relative(side, 7d/16)));
            }
        }
        int opposing = PanellingBlock.bit(Direction.NORTH) | PanellingBlock.bit(Direction.SOUTH);
        var pair = PanellingBlock.withFaces(base, opposing);
        for (int depth = 1; depth <= 8; depth++) {
            world.blocks.put(BlockPos.ZERO, pair.setValue(PanellingBlock.LAYERS, depth));
            assertEquals(depth >= 4, shaded(world, centre));
        }
    }

    private static boolean shaded(Scene world, Vec3 point) {
        var beam = new AABB(point, point).inflate(.002);
        return PictureLighting.shadows(world, Vec3.ZERO, Direction.NORTH,
                LightFixture.GOTHIC_PENDANT, beam, .5).data().m10() != 0;
    }

    @Test
    void closedBlindsKeepTheOpaquePlaneBetweenBothVisibleFaces() {
        var s = Oikos.JOINERY.get("oak_blinds").defaultBlockState().setValue(BlindBlock.POSITION, BlindBlock.Position.CLOSED);
        for (var side : Direction.Plane.HORIZONTAL) {
            var world = new Scene();
            var state = s.setValue(FACING, side);
            world.blocks.put(BlockPos.ZERO, state);
            var centre = BlindBlock.shadow(state).bounds().getCenter();
            var shadow = PictureLighting.shadows(world, centre, side, LightFixture.GOTHIC_WALL,
                    new AABB(BlockPos.ZERO), .25).data();
            float packed = side.getAxis() == Direction.Axis.X ? shadow.m10() : shadow.m30();
            assertTrue(shadowMin(packed) > -.35 / 64 && shadowMin(packed) < 0);
            assertTrue(shadowMax(packed) < .35 / 64 && shadowMax(packed) > 0);
        }
    }

    @Test
    void thinMultifaceBoardsKeepBothCarvedFieldsOutsideThePackedCore() {
        var world = new Scene();
        var base = Oikos.PANELLING.get(0).defaultBlockState();
        for (var face : Direction.values()) for (int layers = 1; layers <= 2; layers++) {
            var mask = PanellingBlock.bit(face) | PanellingBlock.bit(face.getOpposite());
            world.blocks.put(BlockPos.ZERO, PanellingBlock.withFaces(base, mask).setValue(PanellingBlock.LAYERS, layers));
            double recess = PanellingBlock.recess(8.2f / 64, layers, false);
            for (int step = 0; step < 16; step++) {
                var origin = new Vec3(.5,.5,.5).relative(face, 1 + step / 4096.0);
                var data = PictureLighting.shadows(world, origin, face, LightFixture.GOTHIC_PENDANT,
                        new AABB(BlockPos.ZERO), .5).data();
                var axis = face.getAxis();
                float packed = data.get(axis.ordinal() + 1, 0);
                double start = shadowMin(packed) + origin.get(axis);
                double end = shadowMax(packed) + origin.get(axis);
                if (start > .5) {
                    double temp = start;
                    start = 1 - end;
                    end = 1 - temp;
                }
                assertTrue(start >= recess - 1d/256 && end <= layers/8d - recess + 1d/256);
                assertTrue(start < end);
            }
        }
    }

    @Test
    void joinedBlindsUseOneShadowVolumeOrNoneWhenRaised() {
        var world = new Scene();
        var blind = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("oikos", "oak_blinds")).defaultBlockState();
        var origin = new Vec3(.5, 1.375, .5);
        var bounds = new AABB(-2,0,-2, 3,3,3);
        for (var front : Direction.Plane.HORIZONTAL) for (var option : BlindBlock.Position.values()) {
            world.blocks.clear();
            for (int x = -2; x <= 2; x++) for (int y = 0; y < 3; y++) {
                var pos = BlockPos.ZERO.relative(front.getClockWise(), x).above(y);
                world.blocks.put(pos, blind.setValue(BlindBlock.POSITION, option).setValue(FACING, front));
            }
            for (var light : List.of(LightFixture.GOTHIC_PENDANT, LightFixture.GOTHIC_WALL)) {
                var shadows = PictureLighting.shadows(world, origin, Direction.NORTH, light, bounds, .5);
                assertEquals(option == BlindBlock.Position.RAISED, shadows.data().m10() == 0);
                assertEquals(option == BlindBlock.Position.TILTED, shadows.data().m10() < 0);
                assertEquals(0, shadows.data().m11());
                assertEquals(0, shadows.extra().length);
            }
        }
    }

    @Test
    void tiltedBlindGapTestMatchesTheEightOriginalSlatVolumes() {
        var blind = Oikos.JOINERY.get("oak_blinds").defaultBlockState().setValue(BlindBlock.POSITION, BlindBlock.Position.TILTED);
        var slats = BlindBlock.shadow(blind).toAabbs();
        // Sample both ray directions. Include oblique rays entering and leaving
        // through different gaps, with a solid slat between their endpoints.
        for (int i = 0; i < 128; i++) for (int j = 0; j < 128; j++) {
            double low = (Math.min(i, j) + .5) / 128, high = (Math.max(i, j) + .5) / 128;
            boolean blocked = slats.stream().anyMatch(b -> low < b.maxY && high > b.minY);
            double gap = Math.floor(low * 8 + .25);
            assertEquals(blocked, high * 8 > gap + .25);
        }
    }

    @Test
    void candlesUseTheirOriginalThrowsAtOneQuarterOfThePreviousOutput() {
        candle(LightFixture.GOTHIC_DESK, 108f/64, 2.25f, 3.8f, 5.2f);
        candle(LightFixture.GOTHIC_WALL, 139f/64, 2.75f, 3.2f, 4.8f);
        candle(LightFixture.GOTHIC_PENDANT, 222f/64, 3.875f, 4.8f, 7.8f);
    }

    private static void candle(LightFixture f, float standard, float large, float power, float largePower) {
        var a = PictureLighting.profile(f);
        var b = PictureLighting.profile(f, true);
        assertTrue(b.w < a.w && a.w < 0);
        assertEquals(standard, a.y);
        assertEquals(large, b.y);
        assertTrue(b.x > a.x);
        assertEquals(power * a.z / (1 + a.x * a.x + a.z), -4 * a.w, 1e-6);
        assertEquals(largePower * b.z / (1 + b.x * b.x + b.z), -4 * b.w, 1e-6);
    }

    // Match the shader's inclusive high endpoint, including the exact +8 limit.
    static double shadowMin(float packed) { return Math.floor((Math.abs(packed) - 1) / 4096) / 256 - 8; }
    static double shadowMax(float packed) { return ((Math.abs(packed) - 1) % 4096 + 1) / 256.0 - 8; }

    @Test
    void shadowIntervalsRoundTripFromMinusEightThroughPlusEightWithoutHittingTheSentinel() {
        for (int i = -2048; i < 2048; i++) {
            double low = i / 256.0, high = (i + 1) / 256.0;
            float packed = PictureLighting.pack(low, high);
            assertTrue(packed > 0);
            assertEquals(low, shadowMin(packed));
            assertEquals(high, shadowMax(-packed));
        }
        var full = PictureLighting.pack(-8, 8);
        assertEquals(-8, shadowMin(full));
        assertEquals(8, shadowMax(full));
        assertEquals(full, PictureLighting.pack(Math.nextDown(-8d), Math.nextUp(8d)));
    }

    @Test
    void distantWallsAndFloorsAreIndexedAndCastShadowsAcrossChunkEdges() {
        var p = new BlockPos(15, 63, -16);
        for (var block : Oikos.LIGHTS) for (boolean large : new boolean[]{false, true}) {
            var fixture = block.fixture();
            var state = block.defaultBlockState();
            var size = PictureLightBlock.sizeProperty(fixture);
            if (large && !state.hasProperty(size)) continue;
            if (large) state = state.setValue(size, PictureLightBlock.Size.LARGE);
            var scene = new Scene();
            var lamp = PictureLighting.describe(scene, p, state);
            var direction = fixture.flames != null ? Direction.EAST : lamp.cone().y < 0 ? Direction.DOWN : Direction.UP;
            if (fixture.flames != null && block.wallMounted()) direction = state.getValue(FACING);
            // Use the final 1/256 of the throw. A recessed spotlight can
            // reach just a few millimetres into its last intersected block.
            double reach = Math.abs(lamp.cone().y);
            var end = lamp.origin().relative(direction, reach - 1.0 / 256);
            var far = BlockPos.containing(end);
            assertTrue(lamp.affectedBy(far), fixture.id);
            var corner = p.offset(-40, -40, -40);
            var grid = new LightGrid();
            grid.pack(List.of(lamp), corner);
            var cell = BlockPos.containing(end.subtract(Vec3.atLowerCornerOf(corner)).scale(.4));
            assertEquals(1, grid.pixels().get(4 * (cell.getX() + 32 * cell.getY() + 1024 * cell.getZ()) + 1), fixture.id);
            scene.blocks.put(far, Blocks.STONE.defaultBlockState());
            var blocked = PictureLighting.describe(scene, p, state);
            float packed = blocked.data().get(direction.getAxis().ordinal() + 1, 0);
            assertTrue(packed > 0, fixture.id);
            if (direction.getAxisDirection() == Direction.AxisDirection.POSITIVE)
                assertEquals(reach, shadowMax(packed), fixture.id);
            else assertEquals(-reach, shadowMin(packed), fixture.id);
        }
    }

    @Test
    void candleGridIncludesEveryCellTouchingTheSphereAndSkipsItsEmptyCorners() {
        var p = new BlockPos(23_000_000, 63, -23_000_000);
        var corner = p.offset(-40, -40, -40);
        var candle = Oikos.LIGHTS.stream().filter(b -> b.fixture() == LightFixture.GOTHIC_PENDANT)
                .findFirst().orElseThrow();
        var lamp = PictureLighting.describe(new Scene(), p, candle.defaultBlockState());
        var grid = new LightGrid();
        grid.pack(List.of(lamp), corner);
        var data = grid.pixels();
        var origin = lamp.origin().subtract(Vec3.atLowerCornerOf(corner));
        for (int z = 12; z <= 19; z++) for (int y = 12; y <= 19; y++) for (int x = 12; x <= 19; x++) {
            var cell = new AABB(0, 0, 0, 2.5, 2.5, 2.5).move(2.5*x, 2.5*y, 2.5*z);
            var distance = Math.sqrt(cell.distanceToSqr(origin));
            float count = data.get(4 * (x + 32*y + 1024*z) + 1);
            if (distance < lamp.cone().y) assertEquals(1, count);
            if (distance > lamp.cone().y + .03) assertEquals(0, count);
        }
    }

    static class Scene implements BlockGetter {
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        public int getMinBuildHeight() { return -64; }
        public int getHeight() { return 384; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        public BlockState getBlockState(BlockPos pos) { return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
    }
}

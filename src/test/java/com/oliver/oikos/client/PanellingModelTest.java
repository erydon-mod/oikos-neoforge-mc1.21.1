package com.oliver.oikos.client;

import com.google.gson.Gson;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.PanellingBlock;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.oliver.oikos.client.BookshelfPreviewTest.timberOffset;
import static com.oliver.oikos.PanellingBlock.*;
import static com.oliver.oikos.PanellingBlock.Part.*;
import static com.oliver.oikos.client.BookshelfDoorPreviewTest.render;
import static com.oliver.oikos.client.BookshelfPreviewTest.*;
import static org.junit.jupiter.api.Assertions.*;

class PanellingModelTest {
    private static final BlockPos POS = new BlockPos(-17, 63, 15);

    private static PanellingModel panel(OikosClient.Models models, BlockState state, TextureAtlasSprite[] sprites) {
        var block = (PanellingBlock) state.getBlock();
        var fallback = bake(block.wood() + "_" + block.style() + "_panelling", state.getValue(FACING), sprites[0]);
        return assertInstanceOf(PanellingModel.class, models.wrap(fallback, BlockModelShaper.stateToModelLocation(state),
                new TestModelBaker() {
                    public UnbakedModel getModel(ResourceLocation id) { throw new AssertionError(id); }
                    public BakedModel bake(ResourceLocation id, ModelState rotation) {
                        assertEquals("block/" + block.wood() + "_" + block.style() + "_coffered_ceiling", id.getPath());
                        return BookshelfPreviewTest.bake(id.getPath().substring(6), Direction.NORTH, sprites[0], path -> {
                            String[] parts = path.split("/");
                            return sprites[timberOffset(parts[1]) + Integer.parseInt(parts[2])];
                        });
                    }
                }, texture -> {
                    String path = texture.texture().getPath();
                    int tile = Integer.parseInt(path.substring(path.lastIndexOf('/') + 1));
                    return sprites[timberOffset(path.split("/")[1]) + tile];
                }));
    }

    private static int count(Mesh mesh) {
        int[] count = {0};
        mesh.forEach(q -> count[0]++);
        return count[0];
    }

    @Test
    void everyFaceCombinationFitsTheSlabsAndKeepsWorldProjectedGrain() {
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (int mask = 1; mask <= 63; mask++) for (int depth = 1; depth <= 8; depth++) {
                var block = Oikos.PANELLING.get((mask + depth) % Oikos.PANELLING.size());
                var state = withFaces(block.defaultBlockState().setValue(LAYERS, depth), mask);
                float t = depth / 8f;
                var model = panel(models, state, sprites);
                var mesh = render(Map.of(POS, state), POS, model);
                int[] faces = new int[6];
                mesh.forEach(q -> {
                    assertEquals(1, q.faceNormal().length(), .015);
                    var face = q.lightFace();
                    faces[face.ordinal()]++;
                    int tile = Synapheia.repeatTileIndex(POS.getX(), POS.getY(), POS.getZ(), face);
                    int slot = tile + timberOffset(q.tag() == FurnitureMeshes.INLAY
                            ? Oikos.inlayWood(block.wood()) : block.wood());
                    for (int i = 0; i < 4; i++) {
                        float x = q.x(i), y = q.y(i), z = q.z(i);
                        assertTrue(x >= 0 && x <= 1 && y >= 0 && y <= 1 && z >= 0 && z <= 1);
                        assertTrue(x <= t && covers(state, Direction.WEST) || x >= 1-t && covers(state, Direction.EAST)
                                || y <= t && covers(state, Direction.DOWN) || y >= 1-t && covers(state, Direction.UP)
                                || z <= t && covers(state, Direction.NORTH) || z >= 1-t && covers(state, Direction.SOUTH));
                        assertEquals(slot + Synapheia.u(face, x, z), q.u(i) * SLOTS, .003);
                        assertEquals(Synapheia.v(face, y, z), q.v(i), .003);
                    }
                });
                for (var side : Direction.values()) {
                    if (covers(state, side)) assertTrue(faces[side.ordinal()] > 4, state::toString);
                }
                if (depth == 1) assertEquals(count(mesh), model.getQuads(state, null, null).size());
            }
        });
    }

    @Test
    void opposingHalvesAndSealedCellsOnlyDrawOutsideCarvings() {
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var gothic = Oikos.PANELLING.stream().filter(p -> p.style().equals("gothic"))
                    .findFirst().orElseThrow().defaultBlockState().setValue(INLAY, true);
            int one = veneers(models, sprites, gothic) / 2;
            assertTrue(one > 0);
            int ceiling = veneers(models, sprites, withFaces(gothic, bit(Direction.UP))) / 2;
            assertTrue(ceiling > 0);
            for (var face : List.of(Direction.DOWN, Direction.NORTH, Direction.EAST)) {
                int perFace = face == Direction.DOWN ? ceiling : one;
                var pair = withFaces(gothic, bit(face) | bit(face.getOpposite()));
                assertEquals(4 * perFace, veneers(models, sprites, pair.setValue(LAYERS, 3)));
                assertEquals(2 * perFace, veneers(models, sprites, pair.setValue(LAYERS, 4)));
                assertEquals(2 * perFace, veneers(models, sprites, pair.setValue(LAYERS, 8)));
            }
            assertEquals(4 * one + 2 * ceiling, veneers(models, sprites, withFaces(gothic, 63)));
        });
    }

    @Test void floorsAndCeilingsUseTheActualCofferInEveryTimberAndStyle() {
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var block : Oikos.PANELLING) {
                String name = block.wood() + "_" + block.style() + "_coffered_ceiling";
                var source = bake(name, Direction.NORTH, sprites[0]);
                // Subtract only the plain back and four outside walls of the source block.
                int count = source.getQuads(null, null, null).size();
                for (var face : Direction.values()) count += source.getQuads(null, face, null).size();
                int relief = count - 5;
                assertTrue(relief >= 40);
                for (var side : List.of(Direction.UP, Direction.DOWN)) {
                    for (int depth = 1; depth <= 8; depth++) {
                        var state = withFaces(block.defaultBlockState(), bit(side)).setValue(LAYERS, depth);
                        var model = panel(models, state, sprites);
                        var mesh = render(Map.of(POS, state), POS, model);
                        int expected = 2 * relief + 4;
                        assertEquals(expected, count(mesh), name);
                        assertEquals(expected, model.getQuads(state, null, null).size());
                        assertTrue(veneers(models, sprites, state) > 0);
                        if (state.hasProperty(INLAY)) {
                            var plain = state.setValue(INLAY, false);
                            assertEquals(0, veneers(models, sprites, plain));
                            assertEquals(expected, count(render(Map.of(POS, plain), POS, model)));
                        }
                        int n = depth;
                        mesh.forEach(q -> {
                            assertEquals(1, q.faceNormal().length(), .015);
                            for (int i = 0; i < 4; i++) {
                                float y = side == Direction.DOWN ? q.y(i) : 1 - q.y(i);
                                assertTrue(y >= 0 && y <= n / 8f);
                            }
                        });
                    }
                }
            }
        });
    }

    private static int veneers(OikosClient.Models models, TextureAtlasSprite[] sprites, BlockState state) {
        int[] count = {0};
        render(Map.of(POS, state), POS, panel(models, state, sprites)).forEach(q -> {
            if (q.tag() == FurnitureMeshes.INLAY) count[0]++;
        });
        return count[0];
    }

    // The proof uses these actual Indigo vertices, texture tiles and projected UVs.
    @Test
    void cornersShareStilesWithExistingWallsOnBothReturns() throws IOException {
        var scenes = new LinkedHashMap<String, List<float[]>>();
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var entry : List.of("oak/gothic", "walnut/georgian", "ebony/modern")) {
                var block = Oikos.PANELLING.stream().filter(p -> entry.equals(p.wood() + "/" + p.style()))
                        .findFirst().orElseThrow();
                var state = block.defaultBlockState();
                var corner = withFaces(state, bit(Direction.SOUTH) | bit(Direction.WEST));
                var run = new LinkedHashMap<BlockPos, BlockState>();
                for (int i = 0; i < 2; i++) {
                    var single = withPart(state, i == 0 ? BOTTOM : TOP);
                    run.put(POS.above(i), corner);
                    run.put(POS.above(i).north(), single.setValue(FACING, Direction.EAST));
                    run.put(POS.above(i).east(), single.setValue(FACING, Direction.NORTH));
                }
                var drawing = new ArrayList<float[]>();
                run.forEach((pos, piece) -> {
                    var model = panel(models, piece, sprites);
                    var mesh = render(run, pos, model);
                    if (piece == corner) {
                        var returns = new HashSet<Direction>();
                        float seam = pos.equals(POS) ? 1 : 0;
                        mesh.forEach(q -> {
                            boolean east = true, north = true, across = true;
                            for (int i = 0; i < 4; i++) {
                                east &= q.x(i) == .125f && q.z(i) >= .875f;
                                north &= q.z(i) == .875f && q.x(i) <= .125f;
                                across &= q.y(i) == seam;
                            }
                            assertFalse(across, "An end cap cuts through the tall panel");
                            if (east || north) returns.add(q.lightFace());
                        });
                        assertEquals(Set.of(Direction.EAST, Direction.NORTH), returns, "Both inner returns face into the room");
                        for (var dir : List.of(Direction.NORTH, Direction.EAST)) {
                            var broken = new LinkedHashMap<>(run);
                            broken.remove(pos.relative(dir));
                            assertTrue(count(mesh) < count(render(broken, pos, model)), dir::toString);
                        }
                    }
                    var delta = pos.subtract(POS);
                    mesh.forEach(q -> {
                        int tile = Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), q.lightFace());
                        boolean inlay = q.tag() == FurnitureMeshes.INLAY;
                        int slot = timberOffset(inlay ? Oikos.inlayWood(block.wood()) : block.wood()) + tile;
                        float[] row = new float[22];
                        row[0] = inlay ? 1 : 0;
                        row[1] = tile;
                        for (int i = 0; i < 4; i++) {
                            int j = 2 + 5*i;
                            row[j] = delta.getX() + q.x(i);
                            row[j+1] = delta.getY() + q.y(i);
                            row[j+2] = delta.getZ() + q.z(i);
                            row[j+3] = (q.u(i) * SLOTS - slot) * 16;
                            row[j+4] = q.v(i) * 16;
                        }
                        drawing.add(row);
                    });
                });
                scenes.put(entry, drawing);
            }
        });
        Files.writeString(Path.of("panelling-corners.json"), new Gson().toJson(scenes));
    }

    @Test
    void everyDepthFitsItsOutlineAndUsesTheSameWorldGrainTile() {
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            Set<Mesh> shapes = new HashSet<>();
            Set<PanellingModel> unique = new HashSet<>();
            for (var block : Oikos.PANELLING) {
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    if (!singleWall(state) || state.getValue(WATERLOGGED)) continue;
                    var panel = panel(models, state, sprites);
                    assertTrue(SodiumTerrain.furniture(panel));
                    unique.add(panel);
                    shapes.add(panel.body);
                    var mesh = render(Map.of(POS, state), POS, panel);
                    var bounds = state.getCollisionShape(null, POS).bounds();
                    int[] inlays = {0, 0};
                    float[] min = {1}, max = {0};
                    var front = state.getValue(FACING);
                    mesh.forEach(q -> {
                        assertTrue(q.faceNormal().isFinite());
                        assertEquals(1, q.faceNormal().length(), .015);
                        boolean veneer = q.tag() == FurnitureMeshes.INLAY;
                        if (veneer) inlays[q.lightFace() == front ? 0 : 1]++;
                        int tile = Synapheia.repeatTileIndex(POS.getX(), POS.getY(), POS.getZ(), q.lightFace());
                        int slot = tile + timberOffset(veneer ? Oikos.inlayWood(block.wood()) : block.wood());
                        for (int v = 0; v < 4; v++) {
                            float x = q.x(v), y = q.y(v), z = q.z(v);
                            assertTrue(x >= bounds.minX && x <= bounds.maxX && z >= bounds.minZ && z <= bounds.maxZ);
                            assertTrue(y >= 0 && y <= 1);
                            float depth = switch (front) {
                                case NORTH -> z;
                                case SOUTH -> 1 - z;
                                case EAST -> 1 - x;
                                case WEST -> x;
                                default -> throw new AssertionError(front);
                            };
                            min[0] = Math.min(min[0], depth);
                            max[0] = Math.max(max[0], depth);
                            assertEquals(slot + Synapheia.u(q.lightFace(), x, z), q.u(v) * SLOTS, .003);
                            assertEquals(Synapheia.v(q.lightFace(), y, z), q.v(v), .003);
                        }
                    });
                    float start = 1 - state.getValue(LAYERS) / 8f;
                    assertEquals(1f - max[0], min[0] - start, .00001f);
                    var part = storedPart(state);
                    if (part == SINGLE || part == TOP || part == CROWN) {
                        assertEquals(start, min[0]);
                        assertEquals(1f, max[0]);
                    }
                    assertEquals(inlay(state) && hasVeneer(state), inlays[0] > 0);
                    assertEquals(inlays[0], inlays[1]);
                    assertTrue(count(mesh) <= 2 * 411, state::toString);
                }
            }
            assertEquals(3 * 4 * Part.values().length, shapes.size());
            assertEquals(Oikos.WOODS.size() * shapes.size(), unique.size());
        });
    }

    @Test
    void aCorniceLowersOnlyItsOwnFaceIncludingTheLastPanelAtARecessedReturn() {
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var block : Oikos.PANELLING) {
                var trim = Oikos.CORNICES.stream().filter(c -> c.wood().equals(block.wood())
                        && c.style().equals(block.style())).findFirst().orElseThrow().defaultBlockState();
                for (var part : List.of(SINGLE, TOP, CROWN)) for (var face : Direction.Plane.HORIZONTAL) {
                    var state = withPart(block.defaultBlockState(), part).setValue(FACING, face).setValue(LAYERS, 8);
                    var panel = panel(models, state, sprites);
                    var plain = render(Map.of(POS,state), POS, panel);
                    var mount = POS.relative(face);
                    var fitted = render(Map.of(POS,state, mount,trim.setValue(FACING,face)), POS, panel);
                    var a = faceHeights(plain, face);
                    var b = faceHeights(fitted, face);
                    assertNotEquals(a, b);
                    assertTrue(b.stream().anyMatch(y -> Math.abs(y*64-46.5f) < .01), "clear of 48/64 frieze");
                    assertEquals(faceHeights(plain, face.getOpposite()), faceHeights(fitted, face.getOpposite()));

                    var across = face.getClockWise();
                    var turn = mount.relative(across);
                    var thin = state.setValue(FACING, across).setValue(LAYERS, 1);
                    var cells = Map.of(POS,state, mount,thin, turn,trim.setValue(FACING,across),
                            turn.relative(across),trim.setValue(FACING,face));
                    assertEquals(b, faceHeights(render(cells, POS, panel), face), "return reaches diagonal panel");
                    assertEquals(a, faceHeights(render(Map.of(POS,state), POS, panel), face), "removed trim");
                }
            }
        });
    }

    private static Set<Float> faceHeights(Mesh mesh, Direction face) {
        var heights = new HashSet<Float>();
        mesh.forEach(q -> {
            assertTrue(q.faceNormal().isFinite());
            if (q.lightFace() == face) for (int i = 0; i < 4; i++) heights.add(q.y(i));
        });
        return heights;
    }

    private static float frontEdge(Mesh mesh, Direction front) {
        float[] edge = {0};
        mesh.forEach(q -> {
            for (int i = 0; i < 4; i++) {
                float depth = .5f + (q.x(i) - .5f) * front.getStepX() + (q.z(i) - .5f) * front.getStepZ();
                edge[0] = Math.max(edge[0], depth);
            }
        });
        return edge[0];
    }

    @Test
    void eightEqualStepsBringTheMouldingFlushWithTheCabinetTrim() {
        withAtlas(sprites -> {
            var renderer = IndigoRenderer.INSTANCE;
            var cabinets = new CabinetMeshes(renderer, sprites[BRASS], sprites[BRASS-1]);
            var models = new OikosClient.Models(renderer);
            for (var front : Direction.Plane.HORIZONTAL) {
                for (var block : Oikos.PANELLING) {
                    float edge = 0;
                    for (int layers = 1; layers <= 8; layers++) {
                        var state = block.defaultBlockState().setValue(FACING, front).setValue(LAYERS, layers);
                        var model = panel(models, state, sprites);
                        float next = frontEdge(render(Map.of(POS, state), POS, model), front);
                        assertEquals(1 / 8f, next - edge, state::toString);
                        edge = next;
                    }
                    for (var cabinet : Oikos.CABINETS) {
                        if (!cabinet.wood().equals(block.wood())) continue;
                        var trim = cabinets.group(cabinet.style() + "/single/case")[front.get2DDataValue()];
                        assertEquals(frontEdge(trim, front), edge, cabinet.style());
                    }
                }
            }
        });
    }

    private record Corner(float x, float y, float recess) {}

    // Compare the actual forward-facing mouldings in local coordinates, including
    // the tooth spacing and recesses. A thin panel must retain the full profile.
    private static Set<Corner> cornice(Mesh mesh, Direction side, float edge, boolean georgian) {
        Set<Corner> corners = new HashSet<>();
        float bottom = georgian ? .914f : .953f;
        mesh.forEach(q -> {
            if (q.lightFace() != side) return;
            for (int i = 0; i < 4; i++) if (q.y(i) < bottom) return;
            for (int i = 0; i < 4; i++) {
                float z = side == Direction.NORTH ? q.z(i) - edge : edge - q.z(i);
                // Include the bed between the dentils, excluding the case behind the trim.
                if (z >= 0 && z <= (georgian ? 2.25f : 1f) / 64) corners.add(new Corner(q.x(i), q.y(i), z));
            }
        });
        return corners;
    }

    @Test
    void bothPanelCrownsMatchTheCabinetsAtEveryHeight() {
        withAtlas(sprites -> {
            var renderer = IndigoRenderer.INSTANCE;
            var cabinets = new CabinetMeshes(renderer, sprites[BRASS], sprites[BRASS-1]);
            var models = new OikosClient.Models(renderer);
            var north = Direction.NORTH;
            for (var block : Oikos.PANELLING) {
                boolean georgian = block.style().equals("georgian");
                var reference = cabinets.group((georgian ? "georgian" : "modern") + "/single/case")[north.get2DDataValue()];
                var trim = cornice(reference, north, 0, georgian);
                assertFalse(trim.isEmpty());
                if (georgian) assertEquals(19 * 4, trim.stream().filter(p -> p.x > 0 && p.x < 1).count());
                for (var style : georgian ? List.of("georgian") : List.of("modern", "gothic", "glazed")) {
                    for (var part : List.of("single", "top")) {
                        var casework = cabinets.group(style + "/" + part + "/case")[north.get2DDataValue()];
                        assertEquals(trim, cornice(casework, north, 0, georgian), style + "/" + part);
                    }
                }
                for (var part : List.of(SINGLE, TOP, CROWN)) {
                    for (int n = 1; n <= 8; n++) {
                        var state = withPart(block.defaultBlockState(), part).setValue(FACING, north).setValue(LAYERS, n);
                        var mesh = render(Map.of(POS, state), POS, panel(models, state, sprites));
                        assertEquals(trim, cornice(mesh, north, 1 - n / 8f, georgian), state::toString);
                        assertEquals(trim, cornice(mesh, Direction.SOUTH, 1, georgian), state::toString);
                    }
                }
            }
        });
    }

    private record InlayPoint(float x, float y) {
        boolean near(InlayPoint other) {
            // Native 64ths, allowing for independent rounding of the packed meshes.
            return Math.abs(x - other.x) < .02f && Math.abs(y - other.y) < .02f;
        }
    }

    private static void frontInlay(Set<InlayPoint> drawing, Mesh mesh, int level) {
        mesh.forEach(q -> {
            if (q.tag() != FurnitureMeshes.INLAY || q.lightFace() != Direction.NORTH) return;
            for (int i = 0; i < 4; i++) {
                float x = (1 - q.x(i)) * 64, y = (level + q.y(i)) * 64;
                // The leaves stop .2 short of centre. The horizontal cut adds vertices too.
                if (Math.abs(x - 32) > .25f && y != 64) drawing.add(new InlayPoint(x, y));
            }
        });
    }

    @Test
    void tallGothicCabinetLeavesAndPanellingShareTheirInlayDrawings() {
        withAtlas(sprites -> {
            var cabinets = new CabinetMeshes(IndigoRenderer.INSTANCE, sprites[BRASS], sprites[BRASS-1]);
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var gothic = Oikos.PANELLING.stream().filter(p -> p.style().equals("gothic")).findFirst().orElseThrow()
                    .defaultBlockState().setValue(FACING, Direction.NORTH).setValue(LAYERS, 8).setValue(INLAY, true);
            for (var parts : List.of(List.of(BOTTOM, TOP), List.of(MIDDLE, CROWN))) {
                var wall = new HashSet<InlayPoint>();
                var doors = new HashSet<InlayPoint>();
                for (int i = 0; i < parts.size(); i++) {
                    var part = parts.get(i);
                    var state = withPart(gothic, part);
                    var pos = POS.above(i);
                    frontInlay(wall, render(Map.of(pos, state), pos, panel(models, state, sprites)), i);
                    for (var leaf : List.of("left", "right")) {
                        var rotations = cabinets.group("gothic/" + part.getSerializedName() + "/" + leaf);
                        frontInlay(doors, rotations[Direction.NORTH.get2DDataValue()], i);
                    }
                }
                // Compare original corners, allowing either cut to subdivide a face.
                int belowFoil = 75, aboveFoil = 110;
                for (int sign : List.of(-1, 1)) {
                    var shared = wall.stream().filter(p -> sign * (p.x - 32) > 0)
                            .filter(p -> doors.stream().anyMatch(p::near)).toList();
                    String side = parts + (sign < 0 ? " left" : " right");
                    // Two outlined lozenges per lancet.
                    assertTrue(shared.stream().filter(p -> p.y < belowFoil).count() >= 16,
                            side + " lancet");
                    assertTrue(shared.stream().filter(p -> p.y > aboveFoil).count() >= 4,
                            side + " shoulder");
                    // Eleven points on each rim of the quatrefoil, excluding the central joint.
                    assertTrue(shared.stream().filter(p -> p.y > belowFoil && p.y < aboveFoil)
                            .count() >= 22, side + " quatrefoil");
                }
            }
        });
    }

    @Test
    void aWallOnlyHidesTheCarvingItTouches() {
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var wall = Blocks.STONE.defaultBlockState();
            for (var block : Oikos.PANELLING) {
                for (int n : List.of(1, 2, 8)) {
                    var state = block.defaultBlockState().setValue(FACING, Direction.NORTH).setValue(LAYERS, n);
                    var model = panel(models, state, sprites);
                    int exposed = count(render(Map.of(POS, state), POS, model));
                    var against = render(Map.of(POS, state, POS.south(), wall), POS, model);
                    assertTrue(count(against) < exposed);
                    assertEquals(1, frontEdge(against, Direction.SOUTH));
                    assertEquals(n / 8f, frontEdge(against, Direction.NORTH));
                    int opposite = count(render(Map.of(POS, state, POS.north(), wall), POS, model));
                    assertEquals(n == 8 ? count(against) : exposed, opposite);
                    assertEquals(exposed, count(render(Map.of(POS, state, POS.south(),
                            Blocks.GLASS.defaultBlockState()), POS, model)));
                }
            }
        });
    }

    private static Set<Corner> rail(Mesh mesh, float y) {
        Set<Corner> corners = new HashSet<>();
        mesh.forEach(q -> {
            if (q.lightFace().getAxis() != Direction.Axis.Z) return;
            for (int i = 0; i < 4; i++) {
                if (q.y(i) == y) corners.add(new Corner(q.x(i), 0, q.z(i)));
                else assertTrue(Math.abs(q.y(i) - y) > .25f / 64, "thin strip at the rail join");
            }
        });
        return corners;
    }

    // The projecting cross-section at either side of a horizontal break.
    private static Set<Corner> frontRail(Mesh mesh, float join) {
        var corners = new HashSet<Corner>();
        mesh.forEach(q -> {
            // Only the rail spans the full bay. The two side boards end
            // at different depths according to the frame style.
            boolean left = false, right = false;
            for (int i = 0; i < 4; i++) {
                left |= q.x(i) == 0;
                right |= q.x(i) == 1;
            }
            if (!left || !right) return;
            for (int i = 0; i < 4; i++) {
                if (q.z(i) <= 4f / 64 && Math.abs(q.y(i) - join) <= 2.92f / 64) {
                    corners.add(new Corner(q.x(i), q.y(i), q.z(i)));
                }
            }
        });
        return corners;
    }

    @Test
    void everyStackedCabinetRailContinuesTheWallProfile() {
        withAtlas(sprites -> {
            var renderer = IndigoRenderer.INSTANCE;
            var cabinets = new CabinetMeshes(renderer, sprites[BRASS], sprites[BRASS-1]);
            var panels = new PanellingMeshes(renderer);
            int north = Direction.NORTH.get2DDataValue();
            for (var style : List.of("modern", "glazed", "georgian", "gothic")) {
                String panel = style.equals("glazed") ? "modern" : style;
                var wall = panels.sized(panels.group(panel + "/extra/body")[north], Direction.NORTH, 8,
                        PanellingMeshes.Head.NORMAL, PanellingMeshes.Head.NORMAL);
                for (var part : List.of("base", "extra", "middle")) {
                    var unit = cabinets.group(style + "/" + part + "/case")[north];
                    for (int edge = 0; edge <= 1; edge++) {
                        if (edge == 0 && part.equals("base") || edge == 1 && part.equals("middle")) continue;
                        var profile = frontRail(wall, edge);
                        assertTrue(profile.size() >= 6);
                        assertEquals(profile, frontRail(unit, edge), style + "/" + part + " edge " + edge);
                    }
                }
            }
        });
    }

    @Test
    void chairRailMeetsExactlyOnBothSidesWithoutASliver() {
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var block : Oikos.PANELLING) {
                for (int n = 1; n <= 8; n++) {
                    var state = block.defaultBlockState().setValue(FACING, Direction.NORTH).setValue(LAYERS, n);
                    var lower = withPart(state, DADO);
                    var upper = withPart(state, MIDDLE);
                    var wall = Map.of(POS, lower, POS.above(), upper);
                    var lip = rail(render(wall, POS, panel(models, lower, sprites)), 1);
                    assertEquals(4, lip.size());
                    assertEquals(lip, rail(render(wall, POS.above(), panel(models, upper, sprites)), 0));
                }
            }
        });
    }

    @Test
    void onlyFlushNeighboursShareStilesAndBothRenderersUseTheSameMeshes() {
        withAtlas(sprites -> {
            var models = new OikosClient.Models(null);
            for (var block : Oikos.PANELLING) {
                for (var front : Direction.Plane.HORIZONTAL) {
                    for (int layers : List.of(1, 8)) {
                        var state = block.defaultBlockState().setValue(FACING, front).setValue(LAYERS, layers);
                        var panel = panel(models, state, sprites);
                        var left = POS.relative(front.getClockWise());
                        var right = POS.relative(front.getCounterClockWise());
                        var other = state.hasProperty(INLAY) ? state.cycle(INLAY) : state;
                        var run = Map.of(POS, state, left, other, right, state);
                        int alone = count(render(Map.of(POS, state), POS, panel));
                        int joined = count(render(run, POS, panel));
                        assertTrue(joined < alone);
                        assertEquals((joined + alone) / 2, count(render(Map.of(POS, state, left, other), POS, panel)));
                        var reversed = state.setValue(FACING, front.getOpposite());
                        assertEquals(layers == 8 ? joined : alone,
                                count(render(Map.of(POS, state, left, reversed, right, reversed), POS, panel)));
                        for (var mismatch : List.of(state.setValue(FACING, front.getClockWise()), withPart(state, TOP),
                                state.setValue(LAYERS, 2),
                                Oikos.PANELLING.stream().filter(p -> p != block).findFirst().orElseThrow()
                                        .defaultBlockState().setValue(FACING, front))) {
                            assertEquals(alone, count(render(Map.of(POS, state, right, mismatch), POS, panel)));
                        }
                        var world = (BlockAndTintGetter) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> {
                                    assertEquals("getBlockState", method.getName());
                                    return run.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
                                });
                        var quads = new ArrayList<BakedQuad>();
                        new SodiumTerrain(world, POS).render(() -> quads.addAll(panel.getQuads(state, null, null)));
                        assertEquals(joined, quads.size());
                        assertTrue(panel.getQuads(state, front, null).isEmpty());
                        assertEquals(alone, panel.getQuads(state, null, null).size());
                        int tile = Synapheia.repeatTileIndex(-17, 63, 15, front);
                        TextureAtlasSprite grain = sprites[timberOffset(block.wood()) + tile];
                        assertTrue(quads.stream().anyMatch(q -> q.getDirection() == front && q.getSprite() == grain));
                    }
                }
            }
        });
    }
}

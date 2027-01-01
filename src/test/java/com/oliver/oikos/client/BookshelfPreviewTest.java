package com.oliver.oikos.client;

import com.oliver.oikos.BookshelfBlock;
import com.oliver.oikos.BookshelfDoorBlock;
import com.oliver.oikos.Oikos;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.renderer.v1.model.ModelHelper;
import net.fabricmc.fabric.api.renderer.v1.model.SpriteFinder;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class BookshelfPreviewTest {

    // Reserve a separate sprite for every (layout, texture) pair. That makes
    // a stale bank from the other binding visible even when its geometry matches.
    static int timberOffset(String wood) {
        return switch (wood) {
            case "walnut" -> 0;
            case "oak" -> 36;
            case "ebony" -> 72;
            default -> throw new IllegalArgumentException(wood);
        };
    }

    static final int SLOTS = 1024, BRASS = SLOTS - 1, BOOKS = 36, TEXTURES = 12 + 24;
    static final int JOINTS = BOOKS + 12 * TEXTURES, EDGE_LEFT = JOINTS + 12 * TEXTURES;
    static final int EDGE_RIGHT = EDGE_LEFT + TEXTURES;
    private static final int LEFT = 1, RIGHT = 2, ABOVE = 4, BELOW = 8;
    private Binding binding;
    private Map<Direction, BookshelfModel.Bank> books;
    private final Map<Direction, BookshelfModel> shelves = new EnumMap<>(Direction.class);
    private final Set<Integer> jointDesigns = new HashSet<>();

    enum Binding {
        LEATHER("leather", "", 0, 12, 68, 133),
        ALUM_TAWED("alum_tawed", "alum_tawed/", 12, 24, 71, 138);

        final String name, prefix;
        final int offset, count, maxFace, maxPair;

        Binding(String name, String prefix, int offset, int count, int maxFace, int maxPair) {
            this.name = name;
            this.prefix = prefix;
            this.offset = offset;
            this.count = count;
            this.maxFace = maxFace;
            this.maxPair = maxPair;
        }

        String id(String wood) {
            return wood + "_" + name + "_bookshelf";
        }

        BookshelfBlock shelf(String wood) {
            return assertInstanceOf(BookshelfBlock.class, BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("oikos", id(wood))));
        }

        BookshelfDoorBlock door(String wood) {
            return assertInstanceOf(BookshelfDoorBlock.class,
                    BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("oikos", id(wood) + "_door")));
        }

        Binding other() {
            return this == LEATHER ? ALUM_TAWED : LEATHER;
        }

        int slot(QuadView q) {
            assertEquals(-1, q.colorIndex());
            int slot = (int) ((q.u(0) + q.u(1) + q.u(2) + q.u(3)) * SLOTS / 4);
            if (slot >= BOOKS && slot != BRASS) {
                int texture = (slot - BOOKS) % TEXTURES;
                assertTrue(texture >= offset && texture < offset + count, "wrong binding in emitted mesh");
            }
            return slot;
        }
    }

    static void withAtlas(Consumer<TextureAtlasSprite[]> test) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(ResourceLocation.fromNamespaceAndPath("oikos", "furniture"))) {
            new Oikos().onInitialize();
        }
        var atlas = ResourceLocation.fromNamespaceAndPath("oikos", "render_test");
        try (var data = new SpriteContents(atlas, new FrameSize(64, 64), new NativeImage(64, 64, false),
                net.minecraft.server.packs.resources.ResourceMetadata.EMPTY)) {
            var sprites = new TextureAtlasSprite[SLOTS];
            for (int i = 0; i < SLOTS; i++) {
                sprites[i] = new TextureAtlasSprite(atlas, data, 64 * SLOTS, 64, 64 * i, 0) {};
            }
            test.accept(sprites);
        }
    }

    @ParameterizedTest
    @EnumSource(Binding.class)
    void streamedBookQuadsMatchThePackedMeshAndRespectCulling(Binding collection) {
        withAtlas(sprites -> {
            var row = banks(collection, sprites).get(Direction.NORTH).books()[1].upper();
            var expected = new ArrayList<BakedQuad>();
            var finder = (SpriteFinder) Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[]{SpriteFinder.class}, (proxy, method, args) -> sprites[collection.slot((QuadView) args[0])]);
            row.forEach(q -> expected.add(q.toBakedQuad(finder.find(q))));
            var terrain = new SodiumTerrain(null, BlockPos.ZERO, new SodiumTerrain.Scratch());
            var actual = new SodiumTerrain.Quads(terrain, 64);
            var out = new SodiumTerrain.ShelfEmitter(finder, actual, 1 << Direction.UP.get3DDataValue());
            row.outputTo(out);
            row.forEach(q -> out.copyFrom(q).cullFace(Direction.UP).emit());
            assertFalse(expected.isEmpty());
            assertEquals(expected.size(), actual.size());
            for (int i = 0; i < expected.size(); ++i) {
                assertSame(expected.get(i).getSprite(), actual.get(i).getSprite());
                assertEquals(expected.get(i).getDirection(), actual.get(i).getDirection());
                assertArrayEquals(expected.get(i).getVertices(), actual.get(i).getVertices());
            }
        });
    }

    @ParameterizedTest
    @EnumSource(Binding.class)
    void indigoEmitsOnlyTheChosenBooksAndWorldAlignedWood(Binding binding) {
        this.binding = binding;
        withAtlas(sprites -> {
            var renderer = IndigoRenderer.INSTANCE;
            books = banks(binding, sprites);
            for (String wood : List.of("walnut", "oak", "ebony")) {
                var block = binding.shelf(wood);
                var other = binding.shelf(wood.equals("oak") ? "walnut" : "oak");
                var differentBinding = binding.other().shelf(wood);
                for (Direction front : Direction.Plane.HORIZONTAL) {
                    var frame = bake(binding.id(wood), front, sprites[0]);
                    Direction back = front.getOpposite();
                    var shelf = new BookshelfModel(frame, front, renderer, Arrays.copyOf(sprites, BOOKS),
                            books.get(front), books.get(back));
                    assertFalse(shelf.isVanillaAdapter());
                    shelves.put(front, shelf);
                }
                for (Direction front : Direction.Plane.HORIZONTAL) {
                    var state = block.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, front);
                    checkWall(state, other.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, front),
                            differentBinding.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, front.getOpposite()));
                }
            }
        });
        assertEquals(12, jointDesigns.size());
    }

    static Map<Direction, BookshelfModel.Bank> banks(Binding binding, TextureAtlasSprite[] sprites) {
        var result = new EnumMap<Direction, BookshelfModel.Bank>(Direction.class);
        var textures = new HashSet<Integer>();
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            result.put(facing, new BookshelfModel.Bank(
                    bank(binding, facing, "", sprites, textures),
                    bank(binding, facing, "_left", sprites, textures),
                    bank(binding, facing, "_right", sprites, textures)));
        }
        assertEquals(binding.count, textures.size(), "unused book artwork");
        return result;
    }

    private static BookshelfModel.Books[] bank(Binding binding, Direction facing, String suffix,
                                               TextureAtlasSprite[] sprites, Set<Integer> textures) {
        var result = new BookshelfModel.Books[suffix.isEmpty() ? 12 : 13];
        String root = "block/" + binding.name + "/";
        for (int i = 0; i < result.length; i++) {
            String path = suffix.isEmpty() ? "books/" + i : "join/" + (i == 12 ? "edge" : i) + suffix;
            int base = i == 12 ? (suffix.equals("_left") ? EDGE_LEFT : EDGE_RIGHT)
                    : (suffix.isEmpty() ? BOOKS : JOINTS) + i * TEXTURES;
            int slot = base + binding.offset;
            var source = bake(binding.prefix + path, facing, sprites[slot], texture -> {
                assertTrue(texture.startsWith(root), texture);
                int index = Integer.parseInt(texture.substring(root.length()));
                assertTrue(index >= 0 && index < binding.count, texture);
                if (textures.add(index)) {
                    assertNotNull(BookshelfPreviewTest.class.getResource("/assets/oikos/textures/" + texture + ".png"),
                            texture);
                }
                return sprites[slot + index];
            });
            result[i] = BookshelfModel.Books.bake(source, IndigoRenderer.INSTANCE);
        }
        return result;
    }

    private void checkWall(BlockState state, BlockState differentWood, BlockState differentBinding) {
        var front = state.getValue(HorizontalDirectionalBlock.FACING);
        var left = front.getClockWise();
        var right = left.getOpposite();
        var reversed = state.setValue(HorizontalDirectionalBlock.FACING, front.getOpposite());
        var across = state.setValue(HorizontalDirectionalBlock.FACING, left);
        var wall = new HashMap<BlockPos, BlockState>();
        // Cross both signed chunk edges and exercise every layout in the sample library.
        for (var pos : List.of(new BlockPos(15, 63, 15), new BlockPos(-16, -16, -16),
                new BlockPos(11, 64, 3), new BlockPos(12, 64, 3), new BlockPos(13, 64, 3),
                new BlockPos(11, 65, 3), new BlockPos(12, 65, 3), new BlockPos(13, 65, 3))) {
            BlockPos a = pos.relative(left), b = pos.relative(right);
            for (int vertical : List.of(0, ABOVE, BELOW, ABOVE | BELOW)) {
                wall.clear();
                wall.put(a, reversed);
                wall.put(pos, state);
                wall.put(b, state);
                for (var cell : List.of(a, pos, b)) {
                    if ((vertical & ABOVE) != 0) wall.put(cell.above(), state);
                    if ((vertical & BELOW) != 0) wall.put(cell.below(), reversed);
                }
                var center = check(wall, pos, LEFT | RIGHT | vertical, true, false);
                // On the reversed shelf, its screen-left end meets the centre's screen-left end.
                var first = check(wall, a, LEFT | vertical, false, false);
                var last = check(wall, b, LEFT | vertical, false, false);
                assertEquals(center.get(left), first.get(right));
                assertEquals(center.get(right), last.get(left));
                wall.remove(a);
                var end = check(wall, pos, RIGHT | vertical, false, false);
                assertEquals(end.get(right), last.get(left));
            }
            wall.clear();
            wall.put(pos, state);
            wall.put(a, reversed);
            wall.put(b, state);
            wall.put(a.above(), state);
            wall.put(b.below(), state);
            // Stepped stacks must retain both uprights where shelf heights differ.
            check(wall, pos, 0, false, false);
            check(wall, a, ABOVE, false, false);
            check(wall, b, BELOW, false, false);
            check(Map.of(pos, state, a, differentWood, b, across,
                    pos.below(), differentWood, pos.above(), across), pos, 0, false, false);
            check(Map.of(pos, state, a, differentBinding, b, differentBinding,
                    pos.below(), differentBinding, pos.above(), differentBinding), pos, 0, false, false);
            wall.clear();
            wall.put(pos, state);
            check(wall, pos, 0, true, false);
            check(wall, pos, 0, true, true);
        }
    }

    private Map<Direction, Set<Edge>> check(Map<BlockPos, BlockState> wall, BlockPos pos, int mask,
                                            boolean covered, boolean transformed) {
        var state = wall.get(pos);
        Direction front = state.getValue(HorizontalDirectionalBlock.FACING);
        Direction leftSide = front.getClockWise(), rightSide = front.getCounterClockWise();
        var reads = new HashSet<BlockPos>();
        var world = (BlockAndTintGetter) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> {
                    assertEquals("getBlockState", method.getName());
                    var at = ((BlockPos) args[0]).immutable();
                    assertTrue(reads.add(at), "repeated neighbour lookup");
                    if (at.equals(pos.relative(front.getOpposite()))) return Blocks.STONE.defaultBlockState();
                    return wall.getOrDefault(at, Blocks.AIR.defaultBlockState());
                });
        var sink = IndigoRenderer.INSTANCE.meshBuilder();
        var context = (RenderContext) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{RenderContext.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getEmitter" -> sink.getEmitter();
                    case "hasTransform" -> transformed;
                    case "isFaceCulled" -> {
                        assertFalse(transformed);
                        yield covered && args[0] == front.getOpposite();
                    }
                    default -> throw new AssertionError(method);
                });
        shelves.get(front).emitBlockQuads(world, state, pos, null, context);
        int joins = Integer.bitCount(mask & (LEFT | RIGHT));
        boolean skipBack = joins == 0 && covered && !transformed;
        assertTrue(reads.size() >= 4 && reads.size() <= 8 + (skipBack ? 1 : 0));
        var pair = Synapheia.books(pos.getX(), pos.getY(), pos.getZ());
        int phase = Synapheia.rowPhase(pos.getX(), pos.getY(), pos.getZ());
        var a = expectedRows(front, pair.front(), phase);
        var b = expectedRows(front.getOpposite(), pair.back(), phase);
        var edges = new EnumMap<Direction, Set<Edge>>(Direction.class);
        var heights = new HashSet<Integer>();
        int[] counts = new int[6];
        sink.build().forEach(q -> {
            int slot = binding.slot(q);
            if (slot >= JOINTS) {
                counts[5]++;
                checkJoint(q, pos, front, slot, mask, edges);
                return;
            }
            if (slot >= BOOKS) {
                // Each side can reuse the opposite side's upper artwork in its lower row.
                float depth = front.getAxis() == Direction.Axis.X ? q.x(0) : q.z(0);
                boolean onFront = (depth < .5f) == (front.getAxisDirection() == Direction.AxisDirection.NEGATIVE);
                checkBook(q, onFront ? a.get(counts[1]++) : b.get(counts[2]++), mask);
                return;
            }
            counts[0]++;
            if (q.cullFace() == leftSide) counts[3]++;
            if (q.cullFace() == rightSide) counts[4]++;
            Direction face = q.lightFace();
            assertEquals(Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), face), slot);
            for (int i = 0; i < 4; i++) {
                assertEquals(Synapheia.u(face, q.x(i), q.z(i)), q.u(i) * SLOTS - slot, .002);
                assertEquals(Synapheia.v(face, q.y(i), q.z(i)), q.v(i), .002);
                int y = Math.round(q.y(i) * 64);
                // The solid centre divider extends into the unjoined outer boards.
                if (q.cullFace() == null && face.getAxis() == front.getAxis()) assertTrue(y == 1 || y == 63);
                else heights.add(y);
            }
        });
        assertEquals(Set.of(0, (mask & BELOW) != 0 ? 1 : 3, 31, 33, (mask & ABOVE) != 0 ? 63 : 61, 64), heights);
        assertArrayEquals(new int[]{28 - 7 * joins, a.size(), skipBack ? 0 : b.size(),
                (mask & LEFT) == 0 ? 1 : 0, (mask & RIGHT) == 0 ? 1 : 0, 12 * joins}, counts);
        assertEquals(joins, edges.size());
        edges.values().forEach(points -> assertEquals(16, points.size()));
        assertTrue(a.size() <= binding.maxFace && b.size() <= binding.maxFace);
        assertTrue(a.size() + b.size() <= binding.maxPair);
        // At most 14 shared boards and two 12-quad joints in addition to the banks.
        assertTrue(counts[0] + counts[1] + counts[2] + counts[5] <= binding.maxPair + 38);
        return edges;
    }

    private List<BakedQuad> expectedRows(Direction side, int upper, int phase) {
        var originals = books.get(side).books();
        int lower = Synapheia.lowerRow(upper, phase);
        var result = new ArrayList<BakedQuad>(binding.maxFace);
        for (var quad : originals[upper].model().getQuads(null, null, RandomSource.create(0))) {
            if (Float.intBitsToFloat(quad.getVertices()[1]) > .5f) result.add(quad);
        }
        for (var quad : originals[lower].model().getQuads(null, null, RandomSource.create(0))) {
            if (Float.intBitsToFloat(quad.getVertices()[1]) < .5f) result.add(quad);
        }
        return result;
    }

    private void checkBook(QuadView q, BakedQuad original, int mask) {
        // Main volumes retain every original X/Z coordinate and UV, including at both joined ends.
        int[] vertices = original.getVertices();
        assertEquals(original.getDirection(), q.lightFace());
        for (int i = 0; i < 4; i++) {
            float y = Float.intBitsToFloat(vertices[8 * i + 1]);
            if ((mask & BELOW) != 0 && y <= 31 / 64f) y -= 2 / 64f;
            assertEquals(Float.intBitsToFloat(vertices[8 * i]), q.x(i));
            assertEquals(y, q.y(i));
            assertEquals(Float.intBitsToFloat(vertices[8 * i + 2]), q.z(i));
            assertEquals(Float.intBitsToFloat(vertices[8 * i + 4]), q.u(i));
            assertEquals(Float.intBitsToFloat(vertices[8 * i + 5]), q.v(i));
        }
    }

    // Compare both the spines and the page tops across the world boundary, to 1/16 of one texel.
    private record Edge(int binding, Direction face, int depth, int y, int u, int v) {}

    private void checkJoint(QuadView q, BlockPos pos, Direction front, int slot, int mask,
                            Map<Direction, Set<Edge>> edges) {
        boolean alongX = front.getAxis() == Direction.Axis.Z;
        for (int i = 0; i < 4; i++) {
            int across = Math.round(Synapheia.u(front, q.x(i), q.z(i)) * 1024);
            assertTrue(across <= 3 * 16 || across >= 61 * 16);
            if (across != 0 && across != 1024) continue;
            var side = across == 0 ? front.getClockWise() : front.getCounterClockWise();
            float depth = alongX ? q.z(i) : q.x(i);
            var outward = alongX ? (depth < .5 ? Direction.NORTH : Direction.SOUTH)
                    : (depth < .5 ? Direction.WEST : Direction.EAST);
            assertTrue(q.lightFace() == outward || q.lightFace() == Direction.UP);
            BlockPos anchor = side.getAxisDirection() == Direction.AxisDirection.NEGATIVE ? pos.relative(side) : pos;
            int design = Synapheia.joint(anchor.getX(), anchor.getY(), anchor.getZ()).outward(outward);
            assertEquals(design, (slot - JOINTS) / TEXTURES);
            jointDesigns.add(design);
            int height = Math.round(1024 * q.y(i));
            assertTrue(height >= 33 * 16 || height <= 31 * 16);
            if (q.lightFace() == outward && height < 10 * 16) assertEquals((mask & BELOW) != 0 ? 16 : 48, height);
            edges.computeIfAbsent(side, unused -> new HashSet<>()).add(new Edge(slot, q.lightFace(),
                    Math.round(depth * 1024), height, Math.round((q.u(i) * SLOTS - slot) * 1024), Math.round(q.v(i) * 1024)));
        }
    }

    @ParameterizedTest
    @CsvSource({"LEATHER,walnut", "LEATHER,oak", "ALUM_TAWED,walnut", "ALUM_TAWED,oak", "LEATHER,ebony", "ALUM_TAWED,ebony"})
    void positionlessPreviewsPreserveTheFrameAndTwoFullyBakedFacesWithoutARenderer(Binding binding, String timber) {
        var atlas = ResourceLocation.fromNamespaceAndPath("oikos", "test_atlas");
        try (var data = new SpriteContents(atlas, new FrameSize(64, 64), new NativeImage(64, 64, false),
                net.minecraft.server.packs.resources.ResourceMetadata.EMPTY)) {
            var wood = new TextureAtlasSprite(atlas, data, 256, 64, 0, 0) {};
            var front = new TextureAtlasSprite(atlas, data, 256, 64, 64, 0) {};
            var back = new TextureAtlasSprite(atlas, data, 256, 64, 128, 0) {};
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                var frame = bake(binding.id(timber), facing, wood);
                var a = bake(binding.prefix + "books/0", facing, front);
                var b = bake(binding.prefix + "books/1", facing.getOpposite(), back);
                var shelf = new BookshelfModel(frame, facing, null, null,
                        new BookshelfModel.Bank(new BookshelfModel.Books[]{BookshelfModel.Books.bake(a, null)}, null, null),
                        new BookshelfModel.Bank(new BookshelfModel.Books[]{null, BookshelfModel.Books.bake(b, null)}, null, null));
                assertTrue(shelf.isVanillaAdapter());
                RandomSource random = RandomSource.create(0);
                for (int i = 0; i <= ModelHelper.NULL_FACE_ID; i++) {
                    Direction cull = ModelHelper.faceFromIndex(i);
                    var quads = shelf.getQuads(null, cull, random);
                    assertSame(quads, shelf.getQuads(null, cull, random));
                    assertTrue(quads.stream().noneMatch(BakedQuad::isTinted));
                    assertEquals(frame.getQuads(null, cull, random).size() + a.getQuads(null, cull, random).size()
                            + b.getQuads(null, cull, random).size(), quads.size());
                }
                var interior = shelf.getQuads(null, null, random);
                assertTrue(interior.stream().anyMatch(q -> q.getSprite() == front && q.getDirection() == facing));
                assertTrue(interior.stream().anyMatch(q -> q.getSprite() == back && q.getDirection() == facing.getOpposite()));
            }
        }
    }

    static BakedModel bake(String path, Direction facing, TextureAtlasSprite sprite) {
        return bake(path, facing, sprite, ignored -> sprite);
    }

    static BakedModel bake(String path, Direction facing, TextureAtlasSprite sprite, Function<String, TextureAtlasSprite> resolve) {
        var id = ResourceLocation.fromNamespaceAndPath("oikos", "block/" + path);
        var model = read(id);
        model.resolveParents(BookshelfPreviewTest::read);
        // Bake quads directly so this test has no dependency on the live game's item registry.
        var factory = new FaceBakery();
        var rotation = OikosClient.rotation(facing);
        var free = new ArrayList<BakedQuad>();
        var culled = new EnumMap<Direction, List<BakedQuad>>(Direction.class);
        for (Direction side : Direction.values()) {
            culled.put(side, new ArrayList<>());
        }
        for (var element : model.getElements()) {
            element.faces.forEach((side, face) -> {
                var list = face.cullForDirection() == null ? free :
                        culled.get(Direction.rotate(rotation.getRotation().getMatrix(), face.cullForDirection()));
                var textureId = model.getMaterial(face.texture()).texture();
                assertEquals("oikos", textureId.getNamespace(), textureId::toString);
                var texture = resolve.apply(textureId.getPath());
                list.add(factory.bakeQuad(element.from, element.to, face, texture, side, rotation,
                        element.rotation, element.shade));
            });
        }
        return new SimpleBakedModel(free, culled, true, true, true, sprite, model.getTransforms(), null);
    }

    private static BlockModel read(ResourceLocation id) {
        String path = "/assets/" + id.getNamespace() + "/models/" + id.getPath() + ".json";
        try (var reader = new InputStreamReader(BookshelfPreviewTest.class.getClassLoader().getResourceAsStream(path.substring(1)),
                StandardCharsets.UTF_8)) {
            return BlockModel.fromStream(reader);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

package com.oliver.oikos;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockModelDefinition;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSources;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Test the shipped assets with Minecraft's model parser and quad baker, without a client or GPU. */
class BookshelfModelTest {
    // NativeImage ABGR for ERYDON's Bronze Gloss LabPBR map, including non-emissive alpha.
    private static final int POLISHED_METAL = 0xff00ffff;
    private static final int BOOK_GILT = 0xff00ffd5;

    // NativeImage stores the diffuse gold colour in ABGR order.
    private enum Binding {
        LEATHER("leather", 12, 68, 0xff1da0e5),
        ALUM_TAWED("alum_tawed", 24, 69, 0xff1da0e5);

        final String id;
        final int count, maxQuads, gold;

        Binding(String id, int count, int maxQuads, int gold) {
            this.id = id;
            this.count = count;
            this.maxQuads = maxQuads;
            this.gold = gold;
        }

        ResourceLocation model(String path) {
            return ResourceLocation.fromNamespaceAndPath("oikos", "block/" + (this == LEATHER ? "" : id + "/") + path);
        }
    }

    private static Stream<Arguments> shelves() {
        return Stream.of(Binding.values()).flatMap(binding ->
                Stream.of("walnut", "oak", "ebony").map(wood -> Arguments.of(wood, binding)));
    }

    @Test
    void panelItemsResolveEachNamedProfileAndWood() {
        for (String wood : Oikos.WOODS) {
            for (String style : List.of("modern", "gothic", "georgian")) {
                String panel = wood + "_" + style + "_panelling";
                var block = ResourceLocation.fromNamespaceAndPath("oikos", "block/" + panel);
                var item = load(ResourceLocation.fromNamespaceAndPath("oikos", "item/" + panel));
                assertTrue(item.getDependencies().contains(block));
                assertTrue(load(block).getDependencies().contains(ResourceLocation.fromNamespaceAndPath("oikos", "block/panelling/" + style)));
                assertFalse(item.getElements().isEmpty());
                assertEquals(ResourceLocation.fromNamespaceAndPath("oikos", "block/" + wood + "/0"),
                        item.getMaterial("particle").texture());
            }
        }
    }

    @Test
    void modernDoorIconsHaveALevelBronzeLeverInEveryWood() {
        var bronze = ResourceLocation.fromNamespaceAndPath("oikos", "block/cabinet/brass");
        for (String wood : Oikos.WOODS) {
            var icon = load(ResourceLocation.fromNamespaceAndPath("oikos", "item/" + wood + "_modern_panel_door"));
            assertEquals(Set.of(bronze, ResourceLocation.fromNamespaceAndPath("oikos", "block/" + wood + "/0")),
                    bake(icon, BlockModelRotation.X0_Y0));
            var grip = icon.getElements().stream()
                    .filter(e -> e.to.x - e.from.x > 2 && e.to.y - e.from.y < 1 && e.to.z < 7)
                    .filter(e -> bronze.equals(icon.getMaterial(e.faces.get(Direction.NORTH).texture()).texture()))
                    .findFirst().orElseThrow();
            assertNull(grip.rotation, wood);
            assertEquals(53 / 128f, (grip.from.y + grip.to.y) / 32, "Spindle height on a two-block door");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"klismos", "thronos", "georgian", "gothic", "shell"})
    void chairFallbackUsesTheMatchingWoodAndFacesThePlacer(String design) throws IOException {
        for (String wood : Oikos.WOODS) {
            String chair = wood + "_" + design + "_chair";
            var block = ResourceLocation.fromNamespaceAndPath("oikos", "block/" + chair);
            var tile = Set.of(ResourceLocation.fromNamespaceAndPath("oikos", "block/" + wood + "/0"));
            var item = load(ResourceLocation.fromNamespaceAndPath("oikos", "item/" + chair));
            assertTrue(item.getDependencies().contains(block));
            assertEquals(tile, bake(item, BlockModelRotation.X0_Y0));
            try (var reader = reader("/assets/oikos/blockstates/" + chair + ".json")) {
                var states = BlockModelDefinition.fromStream(new BlockModelDefinition.Context(), reader);
                assertEquals(16, states.getVariants().size());
                for (String half : java.util.List.of("lower", "upper")) {
                    for (boolean tucked : new boolean[]{true, false}) {
                        String suffix = tucked ? "_tucked" : "";
                        var part = ResourceLocation.fromNamespaceAndPath("oikos", "block/" + chair + "_" + half + suffix);
                        for (Direction front : Direction.Plane.HORIZONTAL) {
                            String key = "facing=" + front.getSerializedName() + ",half=" + half + ",tucked=" + tucked;
                            var variants = states.getVariant(key).getVariants();
                            assertEquals(1, variants.size());
                            var variant = variants.get(0);
                            assertEquals(part, variant.getModelLocation());
                            assertEquals(front, Direction.rotate(variant.getRotation().getMatrix(), Direction.NORTH));
                            assertEquals(tile, bake(load(part), variant));
                        }
                    }
                }
            }
        }
    }

    private final Map<ResourceLocation, BlockModel> models = new HashMap<>();
    private final Map<ResourceLocation, TextureAtlasSprite> sprites = new HashMap<>();
    private final FaceBakery factory = new FaceBakery();

    @AfterEach
    void closeSprites() {
        sprites.values().forEach(sprite -> sprite.contents().close());
    }

    @ParameterizedTest
    @MethodSource("shelves")
    void placedCaseAndDoubleSidedInventory(String wood, Binding binding) throws IOException {
        String block = wood + "_" + binding.id + "_bookshelf";
        var firstTile = ResourceLocation.fromNamespaceAndPath("oikos", "block/" + wood + "/0");
        BlockModelDefinition states;
        try (var reader = reader("/assets/oikos/blockstates/" + block + ".json")) {
            states = BlockModelDefinition.fromStream(new BlockModelDefinition.Context(), reader);
        }
        assertEquals(4, states.getVariants().size());
        for (Direction front : Direction.Plane.HORIZONTAL) {
            var variants = states.getVariant("facing=" + front.getSerializedName()).getVariants();
            assertEquals(1, variants.size(), "Synapheia selects the books");
            var state = variants.get(0);
            assertEquals(ResourceLocation.fromNamespaceAndPath("oikos", "block/" + block), state.getModelLocation());
            assertEquals(front, Direction.rotate(state.getRotation().getMatrix(), Direction.NORTH));
            var model = load(state.getModelLocation());
            assertEquals(Set.of(firstTile), bake(model, state));
            checkCabinet(model);
        }

        var inventory = checkInventory(block, binding, false);
        assertTrue(inventory.remove(firstTile));
        assertTrue(inventory.stream().allMatch(id -> id.getPath().startsWith("block/" + binding.id + "/")));
    }

    private Set<ResourceLocation> checkInventory(String block, Binding binding, boolean door) {
        var item = load(ResourceLocation.fromNamespaceAndPath("oikos", "item/" + block));
        var parent = ResourceLocation.fromNamespaceAndPath("oikos", "block/" + binding.id + "_bookshelf" + (door ? "_door" : "") + "_inventory");
        assertTrue(item.getDependencies().contains(parent), block);
        if (door) assertTrue(item.getElements().stream().allMatch(e -> e.from.z >= 6 && e.to.z <= 10));
        assertTrue(item.getElements().stream().flatMap(e -> e.faces.values().stream())
                .allMatch(face -> face.tintIndex() == -1), "inventory contains a removable-panel marker");
        for (Direction side : List.of(Direction.NORTH, Direction.SOUTH)) {
            var rows = new HashSet<Boolean>();
            for (var element : item.getElements()) {
                var face = element.faces.get(side);
                if (face != null && item.getMaterial(face.texture()).texture().getPath()
                        .startsWith("block/" + binding.id + "/")) {
                    rows.add(element.from.y >= 8);
                }
            }
            assertEquals(door && side == Direction.SOUTH ? 0 : 2, rows.size(), "item book rows on " + side);
        }
        return bake(item, BlockModelRotation.X0_Y0);
    }

    @ParameterizedTest
    @MethodSource("shelves")
    void doorStatesBakeShallowCasesAndRotateReversedOpenFrames(String wood, Binding binding) throws IOException {
        String shelf = wood + "_" + binding.id + "_bookshelf";
        var tile = ResourceLocation.fromNamespaceAndPath("oikos", "block/" + wood + "/0");
        var pull = ResourceLocation.fromNamespaceAndPath("oikos", "block/door_pull");
        try (var reader = reader("/assets/oikos/blockstates/" + shelf + "_door.json")) {
            var states = BlockModelDefinition.fromStream(new BlockModelDefinition.Context(), reader);
            assertEquals(16, states.getVariants().size());
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                for (boolean open : List.of(false, true)) {
                    String key = "facing=" + facing.getSerializedName() + ",open=" + open;
                    for (boolean back : List.of(false, true)) {
                        var variants = states.getVariant(key + ",swing_back=" + back).getVariants();
                        assertEquals(1, variants.size());
                        var variant = variants.get(0);
                        assertEquals(ResourceLocation.fromNamespaceAndPath("oikos", "block/" + shelf + (open ? "_door_open" : "_door")),
                                variant.getModelLocation());
                        assertEquals(open && back ? facing.getOpposite() : facing,
                                Direction.rotate(variant.getRotation().getMatrix(), Direction.NORTH));
                        var model = load(variant.getModelLocation());
                        assertEquals(Set.of(tile), bake(model, variant));
                        for (var element : model.getElements()) {
                            assertTrue(element.from.z >= 0 && element.to.z <= 4);
                            assertTrue(element.faces.values().stream().noneMatch(f -> f.cullForDirection() == Direction.SOUTH),
                                    "a solid wall behind the passage must not hide the rear face");
                        }
                    }
                }
            }
        }
        var original = load(ResourceLocation.fromNamespaceAndPath("oikos", "item/" + shelf));
        var inventory = bake(original, BlockModelRotation.X0_Y0);
        assertTrue(inventory.add(pull));
        var doorItem = checkInventory(shelf + "_door", binding, true);
        assertTrue(inventory.containsAll(doorItem));
        assertTrue(doorItem.containsAll(Set.of(tile, pull)));
        var item = load(ResourceLocation.fromNamespaceAndPath("oikos", "item/" + shelf + "_door"));
        assertTrue(item.getElements().stream().anyMatch(e -> e.from.z == 9.5f && e.to.z == 9.875f
                && e.from.x == 0 && e.to.x == 16 && e.faces.containsKey(Direction.SOUTH)));
    }

    @Test
    void hiddenDoorPullUsesFlatCabinetBrassAndGlossyMetal() {
        var pull = ResourceLocation.fromNamespaceAndPath("oikos", "block/door_pull");
        try (var colour = image(pull)) {
            for (int pixel : colour.getPixelsRGBA()) assertEquals(0xff1da0e5, pixel);
        }
        for (int pixel : checkMaterials(pull).specular) assertEquals(POLISHED_METAL, pixel);
    }

    private static void checkCabinet(BlockModel model) {
        // Facing north, the viewer's left is east. Only the two end panels disappear on joins.
        var counts = new HashMap<Integer, Integer>();
        var outer = new HashSet<Direction>();
        var panels = new HashSet<AABB>();
        for (var e : model.getElements()) {
            int marker = e.from.x == 15.25f ? 1 : e.to.x == 0.75f ? 2 : -1;
            assertEquals(marker == 1 ? 15.25f : 0, e.from.x);
            assertEquals(marker == 2 ? 0.75f : 16, e.to.x);
            assertTrue(e.from.y >= 0 && e.from.y < e.to.y && e.to.y <= 16);
            assertTrue(e.from.z >= 0 && e.from.z < e.to.z && e.to.z <= 16);
            if (e.faces.containsKey(Direction.NORTH)) {
                assertTrue(e.faces.containsKey(Direction.SOUTH));
                panels.add(new AABB(e.from.x * 4, e.from.y * 4, e.from.z * 4,
                        e.to.x * 4, e.to.y * 4, e.to.z * 4));
            }
            e.faces.forEach((side, face) -> {
                assertEquals(marker, face.tintIndex(), "wrong end marker on " + side);
                counts.merge(marker, 1, Integer::sum);
                if (side.getAxis() == Direction.Axis.Z) {
                    assertEquals(e.from.z == 0 && e.to.z == 16 ? side : null, face.cullForDirection());
                    return;
                }
                if (face.cullForDirection() == null) return;
                assertEquals(side, face.cullForDirection());
                assertTrue(outer.add(side), "repeated outer panel " + side);
                assertEquals(16, e.to.z - e.from.z);
                assertEquals(16, e.to.y - e.from.y);
                assertEquals(side == Direction.EAST ? 1 : side == Direction.WEST ? 2 : -1, marker);
            });
        }
        assertEquals(Map.of(-1, 14, 1, 7, 2, 7), counts);
        assertEquals(Set.of(Direction.UP, Direction.DOWN, Direction.EAST, Direction.WEST), outer);
        // Measure the boards and the removable uprights in native texels.
        assertEquals(Set.of(
                new AABB(0, 0, 0, 64, 3, 64), new AABB(0, 61, 0, 64, 64, 64),
                new AABB(0, 31, 0, 64, 33, 64), new AABB(0, 1, 30, 64, 63, 34),
                new AABB(0, 3, 0, 3, 31, 64), new AABB(0, 33, 0, 3, 61, 64),
                new AABB(61, 3, 0, 64, 31, 64), new AABB(61, 33, 0, 64, 61, 64)
        ), panels);
    }

    @Test
    void keepShaderMapsAvailableWithoutStitchingThemAsExtraColourSprites() throws IOException {
        try (var reader = reader("/assets/minecraft/atlases/blocks.json")) {
            var sources = SpriteSources.FILE_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader))
                    .getOrThrow();
            assertEquals(1, sources.size());
            assertEquals(SpriteSources.FILTER, sources.get(0).type());
            sources.get(0).run(null, new SpriteSource.Output() {
                @Override public void add(ResourceLocation id, SpriteSource.SpriteSupplier region) {
                    fail("Unexpected extra atlas entry " + id);
                }

                @Override public void removeAll(Predicate<ResourceLocation> filter) {
                    var directories = new HashMap<>(Map.of("walnut", 36, "oak", 36, "leather", 12, "alum_tawed", 24,
                            "oak_herringbone", 36, "walnut_herringbone", 36, "basketweave", 36,
                            "oak_floorboards", 36, "walnut_floorboards", 36));
                    for (String name : List.of("ebony", "ebony_floorboards", "ebony_herringbone")) directories.put(name, 36);
                    for (String wood : Oikos.WOODS) {
                        for (String style : List.of("georgian", "gothic", "modern")) {
                            directories.put("inlay/" + wood + "_" + style, 47);
                        }
                    }
                    directories.forEach((dir, count) -> {
                        for (int i = 0; i < count; i++) {
                            var id = ResourceLocation.fromNamespaceAndPath("oikos", "block/" + dir + "/" + i);
                            assertFalse(filter.test(id));
                            assertTrue(filter.test(id.withSuffix("_s")));
                            assertTrue(filter.test(id.withSuffix("_n")));
                        }
                        assertFalse(filter.test(ResourceLocation.fromNamespaceAndPath("oikos", "block/" + dir + "/trim_s")));
                    });
                    for (String path : List.of("cabinet/palette", "cabinet/brass", "door_pull", "chair/gilt", "wine/palette", "wine/glass")) {
                        var id = ResourceLocation.fromNamespaceAndPath("oikos", "block/" + path);
                        assertFalse(filter.test(id));
                        assertTrue(filter.test(id.withSuffix("_s")));
                        assertTrue(filter.test(id.withSuffix("_n")));
                    }
                    assertFalse(filter.test(ResourceLocation.fromNamespaceAndPath("erydon", "block/walnut/0_s")));
                }
            });
        }
    }

    @Test
    void thronosUsesFlatGoldLeafAndGlossyMetalWithoutEmission() {
        var id = ResourceLocation.fromNamespaceAndPath("oikos", "block/chair/gilt");
        try (var leaf = image(id)) {
            for (int pixel : leaf.getPixelsRGBA()) assertEquals(Binding.LEATHER.gold, pixel);
        }
        var maps = checkMaterials(id);
        for (int pixel : maps.specular) assertEquals(POLISHED_METAL, pixel);
        for (int pixel : maps.normal) assertEquals(0xffff8080, pixel);
    }

    @Test
    void bothRepeatMapsHaveUniqueTilesAndPolishedWoodSpeculars() {
        var pixels = new HashSet<IntBuffer>();
        for (var wood : List.of("walnut", "oak", "ebony")) {
            for (int tile = 0; tile < 36; tile++) {
                var id = ResourceLocation.fromNamespaceAndPath("oikos", "block/" + wood + "/" + tile);
                try (var image = image(id)) {
                    assertTrue(pixels.add(IntBuffer.wrap(image.getPixelsRGBA())), "duplicate tile " + id);
                }
                for (int pixel : checkMaterials(id).specular) {
                    int r = pixel & 255, g = pixel >>> 8 & 255, b = pixel >>> 16 & 255;
                    assertTrue(r >= 160 && r <= 220 && g == 10 && b <= 12, id::toString);
                }
            }
        }
    }

    @Test
    void parquetSheetsSupplyDistinctColourTilesAndMatchingLabPbrMaps() {
        var pixels = new HashSet<IntBuffer>();
        for (var pattern : List.of("oak_herringbone", "walnut_herringbone", "basketweave",
                "oak_floorboards", "walnut_floorboards", "ebony_herringbone", "ebony_floorboards")) {
            for (int tile = 0; tile < 36; tile++) {
                var id = ResourceLocation.fromNamespaceAndPath("oikos", "block/" + pattern + "/" + tile);
                try (var image = image(id)) {
                    assertTrue(pixels.add(IntBuffer.wrap(image.getPixelsRGBA())), "duplicate tile " + id);
                }
                var maps = checkMaterials(id);
                assertEquals(64*64, maps.normal.length);
                assertEquals(64*64, maps.specular.length);
                for (int pixel : maps.specular) assertEquals(10, pixel >>> 8 & 255, "polished wood");
            }
        }
    }

    @Test
    void herringboneRecessesOnlyTheMattFillerInAllThreeWoods() {
        for (String wood : Oikos.WOODS) {
            int recessed = 0;
            for (int tile = 0; tile < 36; tile++) {
                var id = ResourceLocation.fromNamespaceAndPath("oikos", "block/" + wood + "_herringbone/" + tile);
                var maps = checkMaterials(id);
                for (int i = 0; i < maps.normal.length; i++) {
                    boolean filler = (maps.specular[i] & 255) < 150;
                    int height = maps.normal[i] >>> 24;
                    assertEquals(filler ? 251 : 255, height, id::toString);
                    if (height < 255) recessed++;
                }
            }
            // Each of the 256 staves owns two edges and their shared corner.
            assertEquals(256 * (48 + 12 - 1), recessed, wood);
        }
    }

    @Test
    void ebonyHerringboneHasTheFineReliefOfPlainEbony() {
        long timberRelief = 0, floorRelief = 0;
        long timberGloss = 0, staveGloss = 0;
        int stavePixels = 0;
        for (int tile = 0; tile < 36; tile++) {
            var timber = checkMaterials(ResourceLocation.fromNamespaceAndPath("oikos", "block/ebony/" + tile));
            var floor = checkMaterials(ResourceLocation.fromNamespaceAndPath("oikos", "block/ebony_herringbone/" + tile));
            for (int i = 0; i < floor.normal.length; i++) {
                for (int shift = 0; shift <= 8; shift += 8) {
                    int plain = (timber.normal[i] >>> shift & 255) - 128;
                    int parquet = (floor.normal[i] >>> shift & 255) - 128;
                    assertTrue(Math.abs(parquet) <= 6, "bevel exceeds the plain ebony grain");
                    timberRelief += plain * plain;
                    floorRelief += parquet * parquet;
                }
                timberGloss += timber.specular[i] & 255;
                int gloss = floor.specular[i] & 255;
                if (gloss >= 150) { // exclude the matt filler
                    staveGloss += gloss;
                    stavePixels++;
                }
            }
        }
        assertEquals(1.0, (double) floorRelief / timberRelief, .05);
        double polish = timberGloss / (36.0 * 64 * 64);
        double staves = (double) staveGloss / stavePixels;
        assertTrue(staves <= polish && staves >= polish - 3);
    }

    @Test
    void allInlaysHave47DifferentCutoutsIncludingATransparentCentre() {
        for (String wood : Oikos.WOODS) {
            for (String style : List.of("georgian", "gothic", "modern")) {
                var seen = new HashSet<BitSet>();
                for (int tile = 0; tile < 47; tile++) {
                    var id = ResourceLocation.fromNamespaceAndPath("oikos", "block/inlay/" + wood + "_" + style + "/" + tile);
                    var maps = checkMaterials(id);
                    var mask = new BitSet(128*128);
                    try (var colour = image(id)) {
                        assertEquals(128, colour.getWidth());
                        assertEquals(128, colour.getHeight());
                        var rgba = colour.getPixelsRGBA();
                        assertEquals(rgba.length, maps.specular.length);
                        assertEquals(rgba.length, maps.normal.length);
                        for (int i = 0; i < rgba.length; i++) {
                            int alpha = rgba[i] >>> 24;
                            assertTrue(alpha == 0 || alpha == 255);
                            if (alpha == 255) mask.set(i);
                            assertEquals(10, maps.specular[i] >>> 8 & 255);
                        }
                    }
                    assertEquals(tile == 26, mask.isEmpty());
                    assertTrue(seen.add(mask), id::toString);
                }
            }
        }
    }

    private static boolean[][] floorJoints(String pattern) {
        // Joint filler has less gloss than the polished wood on either side.
        var joints = new boolean[384][384];
        for (int i = 0; i < 36; i++) {
            var id = ResourceLocation.fromNamespaceAndPath("oikos", "block/" + pattern + "/" + i);
            int[] specular = checkMaterials(id).specular;
            for (int p = 0; p < 64*64; p++) {
                joints[i/6*64 + p/64][i%6*64 + p%64] = (specular[p] & 255) < 150;
            }
        }
        return joints;
    }

    @Test
    void floorboardJointsWrapAcrossTheEntireSixMetreSheet() {
        for (String wood : Oikos.WOODS) {
            var sheet = floorJoints(wood + "_floorboards");
            var offsets = new int[18];
            for (int row = 0; row < offsets.length; row++) {
                // Three courses per metre, 21 + 21 + 22 texels with no drift.
                int start = row*64/3;
                for (int z = start; z < (row+1)*64/3; z++) {
                    int joints = 0;
                    for (int x = 0; x < 384; x++) {
                        if (!sheet[z][x]) continue;
                        if (z != start) {
                            if (z == start+1 && joints == 0) offsets[row] = x;
                            assertEquals(offsets[row] + joints*128, x);
                        }
                        joints++;
                    }
                    assertEquals(z == start ? 384 : 3, joints);
                }
            }
            for (int i = 0; i < offsets.length; i++) {
                int delta = Math.abs(offsets[i] - offsets[(i+1)%offsets.length]);
                assertTrue(Math.min(delta, 128-delta) >= 32);
            }
        }
    }

    @Test
    void herringboneInterlocksAtRightAnglesAcrossBothWraps() {
        for (String wood : Oikos.WOODS) {
            var joints = floorJoints(wood + "_herringbone");
            int horizontal = 0, vertical = 0;
            for (int z = 0; z < 384; z += 12) {
                for (int x = 0; x < 384; x += 12) {
                    // A stave starts where two square-cut edges meet.
                    if (!joints[z+1][x] || !joints[z][x+1]) continue;
                    boolean alongX = !joints[z+1][(x+12)%384];
                    if (alongX) horizontal++;
                    else vertical++;
                    int width = alongX ? 48 : 12, depth = alongX ? 12 : 48;
                    for (int v = 0; v <= depth; v++) {
                        for (int u = 0; u <= width; u++) {
                            assertEquals(u == 0 || u == width || v == 0 || v == depth,
                                    joints[(z+v)%384][(x+u)%384]);
                        }
                    }
                    // The next stave runs across this end, never end to end.
                    assertFalse(joints[(z+depth+(alongX ? 0 : 1))%384][(x+width+(alongX ? 1 : 0))%384]);
                }
            }
            assertEquals(128, horizontal);
            assertEquals(128, vertical);
        }
    }

    private record Maps(int[] normal, int[] specular) {}

    // Blue keeps AO neutral. Only herringbone filler has a separate height test.
    private static Maps checkMaterials(ResourceLocation id) {
        try (var normal = image(id.withSuffix("_n")); var spec = image(id.withSuffix("_s"))) {
            var maps = new Maps(normal.getPixelsRGBA(), spec.getPixelsRGBA());
            boolean herringbone = id.getPath().contains("_herringbone/");
            for (int p : maps.normal) {
                assertEquals(255, p >>> 16 & 255, id::toString);
                if (!herringbone) assertEquals(255, p >>> 24, id::toString);
            }
            for (int p : maps.specular) assertEquals(255, p >>> 24, id::toString);
            return maps;
        }
    }

    private record Size(int width, int height, int depth) {}

    private Map<ResourceLocation, Size> bindingSizes(Binding binding) {
        record RowBinding(ResourceLocation texture, boolean upper) {}
        var sizes = new HashMap<ResourceLocation, Size>();
        var primary = new HashSet<ResourceLocation>();
        var alternate = new HashSet<ResourceLocation>();
        for (int layout = 0; layout < 12; layout++) {
            var model = load(binding.model("books/" + layout));
            var previous = new HashMap<RowBinding, Float>();
            for (var book : model.getElements()) {
                var face = book.faces.get(Direction.NORTH);
                var id = model.getMaterial(face.texture()).texture();
                var uv = face.uv().uvs;
                assertTrue(uv[0] == 0 || uv[0] == 12, id::toString);
                assertEquals(0, uv[1]);
                (uv[0] == 0 ? primary : alternate).add(id);
                var last = previous.put(new RowBinding(id, book.from.y >= 8), uv[0]);
                assertNotEquals(last, uv[0], "repeated volume with identical tooling in layout " + layout);
                boolean flat = face.uv().rotation == 90;
                float x = (book.to.x - book.from.x) * 4, y = (book.to.y - book.from.y) * 4;
                var size = new Size(Math.round(flat ? y : x), Math.round(flat ? x : y),
                        Math.round(4 * (book.to.z - book.from.z)));
                assertEquals(size.width, flat ? y : x, id::toString);
                assertEquals(size.height, flat ? x : y, id::toString);
                assertEquals(size.depth, 4 * (book.to.z - book.from.z), id::toString);
                assertEquals(size.width, 4 * (uv[2] - uv[0]), id::toString);
                assertEquals(size.height, 4 * uv[3], id::toString);
                assertEquals(size, sizes.computeIfAbsent(id, key -> size), id::toString);
                // The binding shown on the spine must also supply the exposed cover and paper.
                float u = uv[0] * 4, v = u == 0 ? 0 : 32;
                book.faces.forEach((side, part) -> {
                    assertEquals(id, model.getMaterial(part.texture()).texture());
                    assertEquals(flat ? (side == Direction.EAST ? 270 : 90) : 0, part.uv().rotation);
                    assertNull(part.cullForDirection());
                    if (side == Direction.NORTH) return;
                    if (flat == (side.getAxis() == Direction.Axis.Y)) {
                        boolean flip = side == Direction.EAST;
                        checkUv(book, side, flip ? 16 + size.depth : 16, v,
                                flip ? 16 : 16 + size.depth, v + size.height);
                    } else {
                        checkUv(book, side, u, 32, u + size.width, 32 + size.depth);
                    }
                });
            }
        }
        assertEquals(binding.count, primary.size());
        assertEquals(primary, alternate, "each binding needs both spine treatments in the book banks");
        return sizes;
    }

    @ParameterizedTest
    @EnumSource(Binding.class)
    void allBindingsUseFlatGoldOnDistinctSpinesAndDecoratedCovers(Binding binding) {
        var masks = new HashSet<BitSet>();
        bindingSizes(binding).forEach((id, size) -> {
            int[] diffuse;
            try (var image = image(id)) {
                diffuse = image.getPixelsRGBA();
            }
            var maps = checkMaterials(id);
            BitSet[] spines = {new BitSet(), new BitSet()};
            var covers = new BitSet();
            var leather = new BitSet();
            var pages = new BitSet();
            int[] pale = new int[2];
            for (int i = 0; i < maps.specular.length; i++) {
                int p = maps.specular[i], x = i % 64, y = i / 64;
                int r = p & 255, g = p >>> 8 & 255, b = p >>> 16 & 255;
                assertTrue(b <= 64, id::toString);
                // Spine and page islands share a column. Covers use the two middle rectangles.
                boolean cover = x >= 16 && x < 48;
                int variant = cover ? y / 32 : x / 48;
                int u = x - (cover ? 16 : 48 * variant), v = y % 32;
                int width = cover ? size.depth : size.width;
                boolean leaf = !cover && y >= 32;
                int height = leaf ? size.depth : size.height;
                boolean inside = u < width && v < height;
                // Four texels of padding keep each colour and shader crop aligned when mipmapped.
                if (!inside && u < width + 4 && v < height + 4) {
                    int edge = i - Math.max(0, v - height + 1) * 64 - Math.max(0, u - width + 1);
                    assertEquals(diffuse[edge], diffuse[i], id::toString);
                    assertEquals(maps.normal[edge], maps.normal[i], id::toString);
                    assertEquals(maps.specular[edge], p, id::toString);
                }
                assertEquals(g >= 230, diffuse[i] == binding.gold, id::toString);
                assertEquals(leaf && u > 0 && u < width - 1 && v > 0 && v < height - 1, g == 6, id::toString);
                if (g >= 230) {
                    assertEquals(BOOK_GILT, p, id::toString);
                    assertTrue(!leaf && u < width + 4 && v < height + 4, id::toString);
                    if (inside) {
                        if (cover) covers.set(variant);
                        else spines[variant].set(v * 64 + u);
                    }
                } else if (g == 6) {
                    assertTrue(r <= 60 && leaf && v < size.depth && u < width, id::toString);
                    pages.set(variant);
                } else {
                    assertTrue(r < 215 && (g == 9 || g == 10), id::toString);
                    if (cover && inside && (diffuse[i] & 255) >= 170 && (diffuse[i] >>> 8 & 255) >= 145
                            && (diffuse[i] >>> 16 & 255) >= 110) pale[variant]++;
                    if (!cover && !leaf && inside) {
                        leather.set(variant);
                        // Several pale volumes share gilt rules but have different ink stamps.
                        if (binding == Binding.ALUM_TAWED && r == 56) spines[variant].set((32 + v) * 64 + u);
                    }
                }
            }
            for (var parts : List.of(covers, pages, leather)) assertEquals(2, parts.cardinality(), id::toString);
            if (binding == Binding.ALUM_TAWED) {
                for (int count : pale) assertTrue(count > size.depth * size.height / 3, id::toString);
            }
            for (var spine : spines) {
                assertFalse(spine.get(0, 32 * 64).isEmpty(), id::toString);
                assertTrue(masks.add(spine), "duplicate spine tooling " + id);
            }
        });
        assertEquals(2 * binding.count, masks.size());
    }

    @ParameterizedTest
    @EnumSource(Binding.class)
    void joinedUprightsBecomeTwoCompleteBooksWithContinuousSpinesAndPageEdges(Binding binding) {
        var sizes = bindingSizes(binding);
        for (int joint = 0; joint < 12; joint++) {
            var left = halves(binding, joint + "_left");
            var right = halves(binding, joint + "_right");
            for (int row = 0; row < 2; row++) {
                var a = left.get(row);
                var b = right.get(row);
                int y = row == 0 ? 3 : 33;
                assertEquals(a.element.from.z, b.element.from.z);
                assertEquals(a.element.to.z, b.element.to.z);
                var size = sizes.get(a.texture);
                assertNotNull(size);
                assertTrue(size.width >= 5 && size.width <= 8, "binding too narrow or wide for a six-texel join");
                if (binding == Binding.ALUM_TAWED) assertEquals(6, size.width);
                // North reads from high X to low X. The top reads the other way.
                float u = b.element.faces.get(Direction.NORTH).uv().uvs[0] * 4;
                assertTrue(u == 0 || u == 48);
                float mid = u + size.width / 2f, end = u + size.width;
                checkHalf(a, size, y, true);
                checkHalf(b, size, y, false);
                assertEquals(a.texture, b.texture);
                checkUv(a.element, Direction.NORTH, mid, 0, end, size.height);
                checkUv(b.element, Direction.NORTH, u, 0, mid, size.height);
                checkUv(a.element, Direction.UP, u, 32, mid, 32 + size.depth);
                checkUv(b.element, Direction.UP, mid, 32, end, 32 + size.depth);
                int v = u == 0 ? 0 : 32;
                checkUv(a.element, Direction.WEST, 16, v, 16 + size.depth, v + size.height);
                checkUv(b.element, Direction.EAST, 16 + size.depth, v, 16, v + size.height);
            }
        }
    }

    @ParameterizedTest
    @EnumSource(Binding.class)
    void doorEdgesUseWholeSpinesAndPageEdgesOnTheThreeTexelStrip(Binding binding) {
        var sizes = bindingSizes(binding);
        for (boolean left : List.of(true, false)) {
            var books = halves(binding, left ? "edge_left" : "edge_right");
            for (int row = 0; row < 2; row++) {
                var book = books.get(row);
                var size = sizes.get(book.texture);
                assertNotNull(size);
                checkHalf(book, size, row == 0 ? 3 : 33, left);
                float u = book.element.faces.get(Direction.NORTH).uv().uvs[0] * 4;
                assertTrue(u == 0 || u == 48);
                int v = u == 0 ? 0 : 32;
                checkUv(book.element, Direction.NORTH, u, 0, u + size.width, size.height);
                checkUv(book.element, Direction.UP, u, 32, u + size.width, 32 + size.depth);
                if (left) checkUv(book.element, Direction.WEST, 16, v, 16 + size.depth, v + size.height);
                else checkUv(book.element, Direction.EAST, 16 + size.depth, v, 16, v + size.height);
            }
        }
    }

    private record Half(BlockElement element, ResourceLocation texture) {}

    private List<Half> halves(Binding binding, String name) {
        var model = load(binding.model("join/" + name));
        for (int y = 0; y < 360; y += 90) bake(model, BlockModelRotation.by(0, y));
        assertEquals(2, model.getElements().size());
        return model.getElements().stream().sorted(Comparator.comparingDouble(e -> e.from.y)).map(e -> {
            var texture = model.getMaterial(e.faces.get(Direction.NORTH).texture()).texture();
            for (var face : e.faces.values()) {
                assertEquals(texture, model.getMaterial(face.texture()).texture());
                assertNull(face.cullForDirection());
                assertEquals(0, face.uv().rotation);
            }
            return new Half(e, texture);
        }).toList();
    }

    private static void checkHalf(Half half, Size size, int y, boolean left) {
        var e = half.element;
        assertEquals(Set.of(Direction.NORTH, Direction.UP, left ? Direction.WEST : Direction.EAST), e.faces.keySet());
        assertEquals(left ? 61 : 0, 4 * e.from.x);
        assertEquals(left ? 64 : 3, 4 * e.to.x);
        assertEquals(y, 4 * e.from.y);
        assertEquals(y + size.height, 4 * e.to.y);
        assertTrue(size.height <= 28 && e.from.z > 0 && e.to.z <= 7.5f);
        assertEquals(size.depth, 4 * (e.to.z - e.from.z));
    }

    private static void checkUv(BlockElement book, Direction face, float u0, float v0, float u1, float v1) {
        assertArrayEquals(new float[]{u0 / 4, v0 / 4, u1 / 4, v1 / 4}, book.faces.get(face).uv().uvs,
                face::getSerializedName);
    }

    @ParameterizedTest
    @EnumSource(Binding.class)
    void twelveDifferentLayoutsFitOneHalfOfTheCaseAndRotateInPlace(Binding binding) {
        var seen = new HashSet<Map<AABB, ResourceLocation>>();
        var bindings = new HashSet<ResourceLocation>();
        var stacks = new HashSet<Integer>();
        for (int layout = 0; layout < 12; layout++) {
            var model = load(binding.model("books/" + layout));
            for (int y = 0; y < 360; y += 90) {
                bindings.addAll(bake(model, BlockModelRotation.by(0, y)));
            }
            assertTrue(faceCount(model) <= binding.maxQuads, "book quad budget per side in " + model.name);
            var books = new HashMap<AABB, ResourceLocation>();
            var westEnds = new HashSet<Boolean>();
            var eastEnds = new HashSet<Boolean>();
            for (var book : model.getElements()) {
                AABB bounds = new AABB(book.from.x, book.from.y, book.from.z, book.to.x, book.to.y, book.to.z);
                assertTrue(bounds.minZ > 0 && bounds.maxZ <= 7.5 && bounds.getZsize() > 0);
                assertTrue(bounds.minX >= 0.75 && bounds.maxX <= 15.25 && bounds.getXsize() > 0);
                assertTrue(bounds.getYsize() > 0);
                assertTrue((bounds.minY >= 0.75 && bounds.maxY <= 7.75)
                        || (bounds.minY >= 8.25 && bounds.maxY <= 15.25));
                assertTrue(books.keySet().stream().noneMatch(bounds::intersects), "overlapping books in " + layout);
                var spine = book.faces.get(Direction.NORTH);
                assertNotNull(spine);
                boolean flat = spine.uv().rotation == 90;
                if (flat) {
                    stacks.add(layout);
                    if (binding == Binding.ALUM_TAWED) {
                        assertTrue(bounds.minX > 0.75 && bounds.maxX < 15.25, "keep stacks away from joins");
                    }
                }
                if (bounds.minY != 0.75 && bounds.minY != 8.25) {
                    assertTrue(flat, "upright book above the shelf");
                    assertTrue(model.getElements().stream().anyMatch(base -> base.to.y == bounds.minY
                            && base.from.x + base.to.x == bounds.minX + bounds.maxX
                            && base.from.z + base.to.z == bounds.minZ + bounds.maxZ
                            && base.faces.get(Direction.NORTH).uv().rotation == 90), "unsupported stack");
                }
                if (bounds.minX == 0.75) {
                    assertTrue(book.faces.containsKey(Direction.WEST));
                    westEnds.add(bounds.minY >= 8);
                }
                if (bounds.maxX == 15.25) {
                    assertTrue(book.faces.containsKey(Direction.EAST));
                    eastEnds.add(bounds.minY >= 8);
                }
                books.put(bounds, model.getMaterial(spine.texture()).texture());
            }
            assertEquals(2, westEnds.size(), "both rows should reach the west upright");
            assertEquals(2, eastEnds.size(), "both rows should reach the east upright");
            assertTrue(seen.add(books), "duplicated layout " + layout);
        }
        assertFalse(stacks.isEmpty());
        if (binding == Binding.ALUM_TAWED) assertEquals(4, stacks.size());
        assertEquals(binding.count, bindings.size());
        for (int i = 0; i < binding.count; i++) {
            assertTrue(bindings.contains(ResourceLocation.fromNamespaceAndPath("oikos", "block/" + binding.id + "/" + i)));
        }
    }

    private static int faceCount(BlockModel model) {
        return model.getElements().stream().mapToInt(e -> e.faces.size()).sum();
    }

    private Set<ResourceLocation> bake(BlockModel model, ModelState settings) {
        var textures = new HashSet<ResourceLocation>();
        var rotation = settings.getRotation().getMatrix();
        for (BlockElement element : model.getElements()) {
            element.faces.forEach((side, face) -> {
                var texture = model.getMaterial(face.texture()).texture();
                assertEquals("oikos", texture.getNamespace(), face.texture());
                textures.add(texture);
                var quad = factory.bakeQuad(element.from, element.to, face, sprite(texture), side, settings,
                        element.rotation, element.shade);
                assertEquals(Direction.rotate(rotation, side), quad.getDirection());
                for (float uv : face.uv().uvs) {
                    assertTrue(uv >= 0 && uv <= 16, model.name);
                }
            });
        }
        return textures;
    }

    private TextureAtlasSprite sprite(ResourceLocation texture) {
        return sprites.computeIfAbsent(texture, id -> {
            var contents = new SpriteContents(id, new FrameSize(64, 64), image(id), net.minecraft.server.packs.resources.ResourceMetadata.EMPTY);
            return new TextureAtlasSprite(InventoryMenu.BLOCK_ATLAS, contents, 512, 512, 64, 64) {};
        });
    }

    private static NativeImage image(ResourceLocation id) {
        try (var stream = resource("/assets/oikos/textures/" + id.getPath() + ".png")) {
            var image = NativeImage.read(stream);
            int edge = id.getPath().startsWith("block/inlay/") ? 128 : 64;
            assertEquals(edge, image.getWidth(), id.toString());
            assertEquals(edge, image.getHeight(), id.toString());
            return image;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private BlockModel load(ResourceLocation id) {
        var model = models.computeIfAbsent(id, BookshelfModelTest::read);
        model.resolveParents(parent -> models.computeIfAbsent(parent, BookshelfModelTest::read));
        return model;
    }

    private static BlockModel read(ResourceLocation id) {
        try (var reader = reader("/assets/" + id.getNamespace() + "/models/" + id.getPath() + ".json")) {
            var model = BlockModel.fromStream(reader);
            model.name = id.toString();
            return model;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static InputStreamReader reader(String path) {
        return new InputStreamReader(resource(path), StandardCharsets.UTF_8);
    }

    private static InputStream resource(String path) {
        var stream = BookshelfModelTest.class.getResourceAsStream(path);
        if (stream == null) stream = BookshelfModelTest.class.getClassLoader().getResourceAsStream(path.substring(1));
        assertNotNull(stream, path);
        return stream;
    }
}

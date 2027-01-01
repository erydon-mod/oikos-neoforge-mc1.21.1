package com.oliver.oikos;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.BlockItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN;
import static org.junit.jupiter.api.Assertions.*;

class BookshelfBlockTest {
    static final List<String> SHELVES = List.of(
            "walnut_leather_bookshelf", "oak_leather_bookshelf", "ebony_leather_bookshelf",
            "walnut_alum_tawed_bookshelf", "oak_alum_tawed_bookshelf", "ebony_alum_tawed_bookshelf");

    @BeforeAll
    static void registerFurniture() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(ResourceLocation.fromNamespaceAndPath("oikos", "furniture"))) {
            new Oikos().onInitialize();
        }
    }

    @Test
    void furnitureRegistersEachShelfAndItsMatchingDoor() {
        assertTrue(BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(ResourceLocation.fromNamespaceAndPath("oikos", "furniture")));
        int count = 2 * SHELVES.size() + Oikos.CABINETS.size() + Oikos.PANELLING.size()
                + Oikos.CHAIRS.size() + Oikos.SOFAS.size() + Oikos.TABLES.size() + Oikos.LIGHTS.size() + Oikos.POLISHED.size()
                + Oikos.SWITCHES.size() + Oikos.COFFERS.size() + Oikos.CORNICES.size() + Oikos.PARQUET.size()
                + Oikos.INLAID.size() + Oikos.BEDROOM.size() + Oikos.JOINERY.size() + Oikos.PANEL_DOORS.size() + Oikos.RAILINGS.size()
                + Oikos.WINE_RACKS.size() + Oikos.WINDOWS.size() + Oikos.SPIRALS.size() + Oikos.BATHROOMS.size();
        assertEquals(count, BuiltInRegistries.BLOCK.keySet().stream().filter(id -> id.getNamespace().equals("oikos")).count());
        assertEquals(count, BuiltInRegistries.ITEM.keySet().stream().filter(id -> id.getNamespace().equals("oikos")).count());
        for (String name : SHELVES) {
            var shelf = registered(name, BookshelfBlock.class);
            var door = registered(name + "_door", BookshelfDoorBlock.class);
            for (String other : SHELVES) {
                var candidate = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("oikos", other));
                assertEquals(name.equals(other), door.matches(candidate), name + "_door with " + other);
            }
            assertEquals(4, shelf.getStateDefinition().getPossibleStates().size());
            assertEquals(16, door.getStateDefinition().getPossibleStates().size());
            for (var block : List.of(shelf, door)) {
                for (Direction player : Direction.Plane.HORIZONTAL) {
                    var placed = block.placedFacing(player);
                    assertEquals(player.getOpposite(), placed.getValue(FACING));
                    assertFalse(BookshelfDoorBlock.isOpen(placed));
                    if (block == door) assertFalse(placed.getValue(BookshelfDoorBlock.SWING_BACK));
                }
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    var facing = state.getValue(FACING);
                    for (var rotation : Rotation.values()) {
                        assertSame(state.setValue(FACING, rotation.rotate(facing)), state.rotate(rotation));
                    }
                    for (var mirror : Mirror.values()) {
                        assertSame(state.setValue(FACING, mirror.mirror(facing)), state.mirror(mirror));
                    }
                    if (state.hasProperty(OPEN) && state.getValue(OPEN)) continue;
                    for (var side : Direction.values()) {
                        var face = state.getFaceOcclusionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, side);
                        boolean solid = block == door ? side == facing : side.getAxis() != facing.getAxis();
                        assertEquals(solid, Block.isShapeFullBlock(face));
                    }
                }
            }
        }
    }

    @Test
    void eachTableHasTwoHeightsAndOneMatchingItem() throws IOException {
        assertEquals(9, Oikos.TABLES.size());
        for (String style : List.of("modern", "georgian", "gothic")) {
            for (String wood : Oikos.WOODS) {
                String path = wood + "_" + style + "_table";
                var table = registered(path, TableBlock.class);
                assertTrue(Oikos.TABLES.contains(table));
                assertEquals(wood, table.wood());
                assertEquals(style, table.style());
                assertEquals(2, table.getStateDefinition().getPossibleStates().size());
                assertTrue(TableBlock.isFull(table.defaultBlockState()));
                assertTrue(TableBlock.isLow(table.defaultBlockState().cycle(TableBlock.HEIGHT)));
                var variants = json("/assets/oikos/blockstates/" + path).getAsJsonObject("variants");
                assertEquals(Set.of("height=full", "height=low"), variants.keySet());
                String model = "oikos:block/" + path;
                assertEquals(model, variants.getAsJsonObject("height=full").get("model").getAsString());
                assertEquals(model + "_low", variants.getAsJsonObject("height=low").get("model").getAsString());
                assertEquals(model, json("/assets/oikos/models/item/" + path).get("parent").getAsString());
                var pool = json("/data/oikos/loot_table/blocks/" + path).getAsJsonArray("pools").get(0).getAsJsonObject();
                var entry = pool.getAsJsonArray("entries").get(0).getAsJsonObject();
                var count = entry.getAsJsonArray("functions").get(0).getAsJsonObject();
                assertEquals("minecraft:set_count", count.get("function").getAsString());
                assertEquals(2, count.get("count").getAsInt());
                var condition = count.getAsJsonArray("conditions").get(0).getAsJsonObject();
                assertEquals("oikos:" + path, condition.get("block").getAsString());
                assertEquals("full", condition.getAsJsonObject("properties").get("height").getAsString());
            }
        }
    }

    private static <T extends Block> T registered(String path, Class<T> type) {
        var id = ResourceLocation.fromNamespaceAndPath("oikos", path);
        var block = assertInstanceOf(type, BuiltInRegistries.BLOCK.get(id));
        var item = assertInstanceOf(BlockItem.class, BuiltInRegistries.ITEM.get(id));
        assertSame(block, item.getBlock());
        assertEquals("block.oikos." + path, item.getDescriptionId());
        return block;
    }

    @Test
    void namesDropsAndTagsKeepDoorsDistinctFromOrdinaryShelves() throws IOException {
        var furniture = new HashSet<String>();
        for (String name : SHELVES) furniture.add("oikos:" + name);
        assertEquals(furniture, tag("minecraft/tags/block/enchantment_power_provider"));
        for (String name : SHELVES) furniture.add("oikos:" + name + "_door");
        assertEquals(furniture, tag("oikos/tags/item/bookshelves"));
        assertEquals(furniture, tag("oikos/tags/block/bookshelves"));
        var cabinets = new HashSet<String>();
        for (var cabinet : Oikos.CABINETS) cabinets.add(BuiltInRegistries.BLOCK.getKey(cabinet).toString());
        assertEquals(cabinets, tag("oikos/tags/item/cabinets"));
        assertEquals(cabinets, tag("oikos/tags/block/cabinets"));
        furniture.addAll(cabinets);
        var panels = new HashSet<String>();
        for (var panel : Oikos.PANELLING) panels.add(BuiltInRegistries.BLOCK.getKey(panel).toString());
        assertEquals(panels, tag("oikos/tags/item/panelling"));
        assertEquals(panels, tag("oikos/tags/block/panelling"));
        furniture.addAll(panels);
        var panelDoors = new HashSet<String>();
        for (var door : Oikos.PANEL_DOORS) panelDoors.add("oikos:" + door.path());
        assertEquals(9, panelDoors.size());
        assertEquals(panelDoors, tag("oikos/tags/item/panel_doors"));
        assertEquals(panelDoors, tag("oikos/tags/block/panel_doors"));
        furniture.addAll(panelDoors);
        var chairs = new HashSet<String>();
        for (var chair : Oikos.CHAIRS) chairs.add(BuiltInRegistries.BLOCK.getKey(chair).toString());
        assertEquals(chairs, tag("oikos/tags/item/chairs"));
        assertEquals(chairs, tag("oikos/tags/block/chairs"));
        furniture.addAll(chairs);
        var sofas = new HashSet<String>();
        for (var sofa : Oikos.SOFAS) sofas.add(BuiltInRegistries.BLOCK.getKey(sofa).toString());
        assertEquals(9, sofas.size());
        assertEquals(sofas, tag("oikos/tags/item/sofas"));
        assertEquals(sofas, tag("oikos/tags/block/sofas"));
        furniture.addAll(sofas);
        var tables = new HashSet<String>();
        for (var table : Oikos.TABLES) tables.add(BuiltInRegistries.BLOCK.getKey(table).toString());
        assertEquals(tables, tag("oikos/tags/item/tables"));
        assertEquals(tables, tag("oikos/tags/block/tables"));
        furniture.addAll(tables);
        var bedroom = new HashSet<String>();
        for (var piece : Oikos.BEDROOM) bedroom.add("oikos:" + piece.path());
        assertEquals(36, bedroom.size());
        assertEquals(bedroom, tag("oikos/tags/item/bedroom"));
        assertEquals(bedroom, tag("oikos/tags/block/bedroom"));
        furniture.addAll(bedroom);
        var coffers = new HashSet<String>();
        for (var coffer : Oikos.COFFERS) coffers.add("oikos:" + coffer.path());
        assertEquals(coffers, tag("oikos/tags/block/coffered_ceilings"));
        assertEquals(coffers, tag("oikos/tags/item/coffered_ceilings"));
        furniture.addAll(coffers);
        var trim = new HashSet<String>();
        for (var cornice : Oikos.CORNICES) trim.add("oikos:" + cornice.path());
        assertEquals(108, Oikos.INLAID.size());
        var inlaid = new HashSet<String>();
        Oikos.INLAID.forEach((name, floor) -> {
            assertSame(floor.block(), registered(name, Block.class));
            inlaid.add("oikos:" + name);
        });
        furniture.addAll(inlaid);
        var parquet = new HashSet<String>();
        for (var name : Oikos.PARQUET.keySet()) parquet.add("oikos:" + name);
        for (var kind : List.of("block", "item")) {
            assertEquals(trim, tag("oikos/tags/" + kind + "/cornices"));
            assertEquals(parquet, tag("oikos/tags/" + kind + "/parquet"));
            assertEquals(inlaid, tag("oikos/tags/" + kind + "/inlaid_flooring"));
        }
        furniture.addAll(trim);
        furniture.addAll(parquet);
        for (var id : Oikos.POLISHED.keySet()) furniture.add("oikos:" + id);
        assertEquals(39, Oikos.JOINERY.size());
        for (var id : Oikos.JOINERY.keySet()) furniture.add("oikos:" + id);
        assertEquals(15, Oikos.WINDOWS.size());
        assertEquals(3, Oikos.SPIRALS.size());
        for (var id : Oikos.WINDOWS.keySet()) furniture.add("oikos:" + id);
        for (var id : Oikos.SPIRALS.keySet()) furniture.add("oikos:" + id);
        var walls = new HashSet<String>();
        for (String wood : Oikos.WOODS) walls.add("oikos:" + wood + "_georgian_wall");
        assertEquals(walls, tag("oikos/tags/item/georgian_walls"));
        assertEquals(walls, tag("oikos/tags/block/georgian_walls"));
        furniture.addAll(walls);
        var racks = new HashSet<String>();
        for (String species : Oikos.WOODS) racks.add("oikos:" + species + "_wine_rack");
        assertEquals(racks, tag("oikos/tags/item/wine_racks"));
        assertEquals(racks, tag("oikos/tags/block/wine_racks"));
        furniture.addAll(racks);
        assertEquals(furniture, tag("minecraft/tags/block/mineable/axe"));
        var lights = new HashSet<String>();
        for (var fixture : LightFixture.values()) lights.add("oikos:" + fixture.id);
        for (var plate : Oikos.SWITCHES) lights.add("oikos:" + plate.path());
        assertEquals(9, Oikos.RAILINGS.size());
        var rails = new HashSet<String>();
        for (var rail : Oikos.RAILINGS) if (!rail.timber()) rails.add("oikos:" + rail.path());
        assertEquals(6, rails.size());
        assertEquals(rails, tag("oikos/tags/item/railings"));
        assertEquals(rails, tag("oikos/tags/block/railings"));
        assertTrue(java.util.Collections.disjoint(rails, tag("oikos/tags/item/lights")));
        lights.addAll(rails);
        var bathrooms = new HashSet<String>();
        for (var block : Oikos.BATHROOMS) bathrooms.add(BuiltInRegistries.BLOCK.getKey(block).toString());
        assertEquals(bathrooms, tag("oikos/tags/item/bathrooms"));
        assertEquals(bathrooms, tag("oikos/tags/block/bathrooms"));
        var pickaxe = new HashSet<>(lights);
        pickaxe.addAll(bathrooms);
        assertEquals(pickaxe, tag("minecraft/tags/block/mineable/pickaxe"));
        furniture.addAll(bathrooms);
        furniture.addAll(lights);
        for (String name : furniture) {
            var loot = json("/data/oikos/loot_table/blocks/" + ResourceLocation.parse(name).getPath());
            var entries = loot.getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries");
            assertEquals(1, entries.size());
            var entry = entries.get(0).getAsJsonObject();
            assertEquals("minecraft:item", entry.get("type").getAsString());
            assertEquals(name, entry.get("name").getAsString());
            if (name.endsWith("_arch_layer") || name.endsWith("_coffered_ceiling")) {
                var counts = entry.getAsJsonArray("functions");
                assertEquals(7, counts.size());
                for (int n = 2; n <= 8; n++) {
                    var count = counts.get(n - 2).getAsJsonObject();
                    assertEquals("minecraft:set_count", count.get("function").getAsString());
                    assertEquals(n, count.get("count").getAsInt());
                    var condition = count.getAsJsonArray("conditions").get(0).getAsJsonObject();
                    assertEquals(name, condition.get("block").getAsString());
                    assertEquals(n, condition.getAsJsonObject("properties").get("layers").getAsInt());
                }
            }
            boolean paired = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(name)).defaultBlockState().hasProperty(BathroomBlock.SECONDARY);
            if (chairs.contains(name) || paired) {
                var rule = entry.getAsJsonArray("conditions").get(0).getAsJsonObject();
                if (name.endsWith("_shower_cubicle")) {
                    assertEquals("minecraft:any_of", rule.get("condition").getAsString());
                    var terms = rule.getAsJsonArray("terms");
                    assertEquals(2, terms.size());
                    var added = terms.get(1).getAsJsonObject();
                    assertEquals("minecraft:block_state_property", added.get("condition").getAsString());
                    assertEquals(name, added.get("block").getAsString());
                    assertEquals("true", added.getAsJsonObject("properties").get("extension").getAsString());
                    rule = terms.get(0).getAsJsonObject();
                }
                assertEquals("minecraft:block_state_property", rule.get("condition").getAsString());
                assertEquals(name, rule.get("block").getAsString());
                assertEquals(paired ? "false" : "lower",
                        rule.getAsJsonObject("properties").get(paired ? "secondary" : "half").getAsString());
            }
        }
        for (String locale : List.of("en_us", "fr_fr", "de_de", "es_es", "ja_jp")) {
            var lang = json("/assets/oikos/lang/" + locale);
            assertEquals("ERYDON Oikos", lang.get("itemGroup.oikos.furniture").getAsString());
            for (int i = 0; i < 10; i++) assertTrue(lang.has("oikos.display." + i));
            assertTrue(lang.has("oikos.inlay.on") && lang.has("oikos.inlay.off"));
            assertFalse(lang.get("oikos.coffer.layers").getAsString().isBlank());
            var labels = new HashSet<String>();
            for (String name : furniture) {
                String key = BuiltInRegistries.ITEM.get(ResourceLocation.parse(name)).getDescriptionId();
                assertTrue(lang.has(key), locale + " missing " + key);
                String label = lang.get(key).getAsString();
                assertTrue(!label.isBlank() && labels.add(label), locale + " " + key);
            }
        }
    }

    @Test
    void stylesExtendSharedBlockAndItemTagsWithAllFinishes() throws IOException {
        var names = json("/assets/oikos/lang/en_us");
        for (String style : List.of("Modern", "Georgian", "Gothic")) {
            String profile = style.toLowerCase(Locale.ROOT);
            var members = new HashSet<String>();
            for (var block : Oikos.BATHROOMS) {
                if (block.path().startsWith(profile + "_")) members.add("oikos:" + block.path());
            }
            for (String wood : Oikos.WOODS) {
                String label = style + " " + Character.toUpperCase(wood.charAt(0)) + wood.substring(1);
                String panel = wood + "_" + profile + "_panelling";
                members.add("oikos:" + panel);
                assertEquals(label + " Panelling", names.get("block.oikos." + panel).getAsString());
                if (profile.equals("georgian")) members.add("oikos:" + wood + "_georgian_wall");
                if (profile.equals("georgian")) members.add("oikos:" + wood + "_window_french_georgian");
                if (profile.equals("gothic")) members.add("oikos:" + wood + "_window_gothic");
                if (profile.equals("modern")) members.add("oikos:" + wood + "_window_modern");
                String id = wood + "_" + profile + "_cabinet";
                members.add("oikos:" + id);
                for (String form : List.of("arch", "arch_layer", "alcove", "surround", "panel_door"))
                    members.add("oikos:" + wood + "_" + profile + "_" + form);
                assertEquals(label + " Cabinet", names.get("block.oikos." + id).getAsString());
                String ceiling = wood + "_" + profile + "_coffered_ceiling";
                members.add("oikos:" + ceiling);
                assertEquals(label + " Coffered Ceiling", names.get("block.oikos." + ceiling).getAsString());
                String cornice = wood + "_" + profile + "_cornice";
                members.add("oikos:" + cornice);
                assertEquals(label + " Cornice", names.get("block.oikos." + cornice).getAsString());
                String sofa = wood + "_" + profile + "_sofa";
                members.add("oikos:" + sofa);
                assertEquals(label + " Sofa", names.get("block.oikos." + sofa).getAsString());
                String table = wood + "_" + profile + "_table";
                members.add("oikos:" + table);
                assertEquals(label + " Table", names.get("block.oikos." + table).getAsString());
                boolean modern = profile.equals("modern");
                String chair = wood + "_" + (modern ? "shell" : profile) + "_chair";
                members.add("oikos:" + chair);
                assertEquals(label + (modern ? " Shell Chair" : " Chair"),
                        names.get("block.oikos." + chair).getAsString());
            }
            for (var piece : Oikos.BEDROOM) {
                if (piece.style().equals(profile)) members.add("oikos:" + piece.path());
            }
            members.add("oikos:" + profile + "_light_switch");
            for (String metal : List.of("bronze", "iron")) {
                var id = metal + "_" + profile + "_railing";
                members.add("oikos:" + id);
                assertTrue(tag("color/tags/item/" + metal).contains("oikos:" + id));
            }
            Oikos.INLAID.forEach((name, floor) -> {
                if (floor.trim().endsWith("_" + profile)) members.add("oikos:" + name);
            });
            for (var fixture : LightFixture.values()) {
                if (fixture.id.startsWith(profile + "_") || fixture.spotlight() && profile.equals("modern")) members.add("oikos:" + fixture.id);
            }
            for (String kind : List.of("item", "block")) {
                assertEquals(members, tag("style/tags/" + kind + "/" + profile));
            }
        }
        for (String kind : List.of("item", "block")) {
            for (String style : List.of("romanesque", "byzantine")) {
                assertEquals(Set.of("oikos:oak_window_" + style, "oikos:walnut_window_" + style,
                                "oikos:ebony_window_" + style), tag("style/tags/" + kind + "/" + style));
            }
            assertEquals(Set.of("oikos:oak_klismos_chair", "oikos:walnut_klismos_chair",
                            "oikos:oak_thronos_chair", "oikos:walnut_thronos_chair",
                            "oikos:ebony_klismos_chair", "oikos:ebony_thronos_chair"),
                    tag("style/tags/" + kind + "/greek"));
        }
    }

    @Test
    void allCreativeItemsHaveACompleteLithothecaProfileAndTagsForBothRegistries() throws IOException {
        var data = json("/assets/oikos/lithotheca");
        assertEquals(1, data.get("schemaVersion").getAsInt());
        var ids = new HashSet<String>();
        var metal = tag("material/tags/item/metal");
        var wood = tag("material/tags/item/wood");
        var ceramic = tag("material/tags/item/ceramic");
        assertEquals(tag("oikos/tags/item/bathrooms"), ceramic);
        var all = new HashSet<String>();
        for (var id : BuiltInRegistries.ITEM.keySet()) if (id.getNamespace().equals("oikos")) all.add(id.toString());
        for (var key : List.of("material/wood", "material/metal", "material/ceramic", "oikos/bathrooms", "color/bronze", "color/iron",
                "color/brass", "color/silver", "color/black", "color/white", "oikos/spotlights", "oikos/railings", "oikos/arches", "oikos/alcoves",
                "oikos/arch_layers", "oikos/surrounds", "oikos/blinds", "oikos/lights", "oikos/switches", "oikos/mirrors",
                "oikos/oak", "oikos/walnut", "oikos/ebony", "oikos/georgian_walls", "oikos/hidden_doors", "oikos/dressing_tables",
                "oikos/four_poster_beds", "oikos/bedside_tables", "oikos/sconces")) {
            var items = tag(key.replace("/", "/tags/item/"));
            assertEquals(items, tag(key.replace("/", "/tags/block/")));
            assertFalse(items.isEmpty());
            assertTrue(all.containsAll(items));
        }
        for (var entry : data.getAsJsonArray("entries")) {
            var row = entry.getAsJsonObject();
            String id = row.get("id").getAsString();
            assertTrue(ids.add(id));
            var terms = row.getAsJsonArray("searchTerms");
            assertTrue(terms.size() <= 16, id);
            for (var term : terms) {
                String value = term.getAsString();
                assertTrue(!value.isBlank() && value.length() <= 80, id + " " + value);
            }
            assertEquals(1, (wood.contains(id) ? 1 : 0) + (metal.contains(id) ? 1 : 0) + (ceramic.contains(id) ? 1 : 0), id);
            assertEquals(ceramic.contains(id), "Ceramic".equals(row.get("material").getAsString()), id);
            if (id.endsWith("_arch_layer")) {
                assertTrue(wood.contains(id));
                assertEquals("Arch Layer", row.get("form").getAsString());
                assertTrue(tag("oikos/tags/item/arches").contains(id));
                assertTrue(tag("oikos/tags/item/arch_layers").contains(id));
            }
            assertEquals(metal.contains(id), Set.of("Bronze", "Iron", "Brass", "Silver", "Metal").contains(row.get("material").getAsString()));
            if (id.endsWith("_railing")) {
                assertEquals("Railing", row.get("form").getAsString());
                assertEquals(id.startsWith("oikos:iron_") ? "Iron" : "Bronze", row.get("material").getAsString());
            }
            for (String name : List.of("material", "category", "finish", "form")) {
                assertFalse(row.get(name).getAsString().isBlank());
                assertNotEquals("Unclassified", row.get(name).getAsString());
            }
            if (id.endsWith("_sofa") || id.endsWith("_four_poster_bed") || id.endsWith("_table_lamp")) {
                assertEquals("Silk", row.get("finish").getAsString(), id);
                assertTrue(terms.toString().contains("duck egg burgundy ivory white light grey dark blue moss"), id);
            }
            if (id.startsWith("oikos:oak_")) for (String species : Oikos.WOODS) {
                var twin = id.replace("oikos:oak_", "oikos:" + species + "_");
                assertTrue(all.contains(twin), id);
                assertEquals(BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).getStateDefinition().getProperties().stream().toList(),
                        BuiltInRegistries.BLOCK.get(ResourceLocation.parse(twin)).getStateDefinition().getProperties().stream().toList());
            }
        }
        assertEquals(all, ids);
        for (String species : Oikos.WOODS) {
            assertEquals(113, all.stream().filter(id -> id.startsWith("oikos:" + species + "_")).count());
        }
    }

    private static Set<String> tag(String path) throws IOException {
        var tag = json("/data/" + path);
        assertFalse(tag.get("replace").getAsBoolean());
        var names = new HashSet<String>();
        tag.getAsJsonArray("values").forEach(value -> assertTrue(names.add(value.getAsString())));
        return names;
    }

    private static JsonObject json(String path) throws IOException {
        try (var input = BookshelfBlockTest.class.getResourceAsStream(path + ".json")) {
            assertNotNull(input, path);
            return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}

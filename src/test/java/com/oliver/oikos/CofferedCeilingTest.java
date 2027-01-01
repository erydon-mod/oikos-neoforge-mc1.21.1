package com.oliver.oikos;

import com.google.gson.JsonParser;
import com.oliver.oikos.client.DoorTargeting;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.NbtOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static com.oliver.oikos.CeilingLightBlock.PART;
import static com.oliver.oikos.CeilingLightBlock.Part;
import static com.oliver.oikos.CofferedCeilingBlock.Mount;
import static com.oliver.oikos.CofferedCeilingBlock.LAYERS;
import static com.oliver.oikos.CofferedCeilingBlock.mount;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HANGING;
import static net.minecraft.world.phys.shapes.BooleanOp.*;
import static net.minecraft.core.Direction.Axis.*;
import static org.junit.jupiter.api.Assertions.*;

class CofferedCeilingTest {
    private static final BlockPos ROOF = new BlockPos(-16, 72, 15);
    private static final BlockPos LAMP = ROOF.below();

    @BeforeAll
    static void register() {
        BookshelfBlockTest.registerFurniture();
    }

    @Test
    void savedCeilingsWithoutPropertiesKeepTheOriginalFullBay() {
        var lookup = BuiltInRegistries.BLOCK.asLookup();
        for (var block : Oikos.COFFERS) {
            var legacy = new CompoundTag();
            legacy.putString("Name", "oikos:" + block.path());
            assertEquals(8, block.defaultBlockState().getValue(LAYERS));
            for (int i = 0; i < 2; i++) {
                if (i == 1) legacy.put("Properties", new CompoundTag());
                assertSame(block.defaultBlockState(), NbtUtils.readBlockState(lookup, legacy));
                assertSame(block.defaultBlockState(), BlockState.CODEC.parse(NbtOps.INSTANCE, legacy).result().orElseThrow());
            }
            for (var state : block.getStateDefinition().getPossibleStates()) {
                var saved = NbtUtils.writeBlockState(state);
                assertSame(state, NbtUtils.readBlockState(lookup, saved));
                assertSame(state, BlockState.CODEC.parse(NbtOps.INSTANCE, saved).result().orElseThrow());
            }
        }
    }

    @Test
    void growOnlyFromBelowAndSneakToPlaceAnAdjacentBay() {
        var air = Blocks.AIR.defaultBlockState();
        for (var block : Oikos.COFFERS) {
            var held = new ItemStack(block);
            var other = new ItemStack(Oikos.COFFERS.stream().filter(b -> b != block).findFirst().orElseThrow());
            var state = block.placement(air, Direction.DOWN, held, false, false);
            for (int n = 1; n <= 8; n++) {
                assertSame(block.defaultBlockState().setValue(LAYERS, n), state);
                var room = new Room(state, air);
                assertTrue(state.isFaceSturdy(room, ROOF, Direction.UP));
                assertTrue(state.isFaceSturdy(room, ROOF, Direction.DOWN));
                assertEquals(n == 8, state.isFaceSturdy(room, ROOF, Direction.EAST));
                var shape = state.getShape(room, ROOF);
                assertSame(shape, state.getCollisionShape(room, ROOF));
                assertEquals(1 - n/8., shape.min(Y));
                assertEquals(1, shape.max(Y));
                var start = Vec3.atCenterOf(LAMP);
                var end = Vec3.atCenterOf(ROOF.above());
                assertEquals(ROOF.getY() + CofferedCeilingBlock.deck(n), shape.clip(start, end, ROOF).getLocation().y);
                var chain = new Room(state, Blocks.CHAIN.defaultBlockState());
                assertEquals(ROOF.getY(), state.getCollisionShape(chain, ROOF).clip(start, end, ROOF).getLocation().y);
                assertEquals(CofferedCeilingBlock.deck(n), SpotlightMount.rise(state));
                var next = n == 8 ? null : state.setValue(LAYERS, n+1);
                for (var side : Direction.values()) {
                    assertSame(side == Direction.DOWN ? next : null, block.placement(state, side, held, true, false));
                    assertNull(block.placement(state, side, held, true, true));
                    assertNull(block.placement(state, side, held, false, true));
                    assertNull(block.placement(state, side, held, false, false));
                    assertNull(block.placement(state, side, other, true, false));
                    assertEquals(1, block.placement(air, side, held, false, true).getValue(LAYERS));
                    assertEquals(1, block.placement(air, side, held, false, false).getValue(LAYERS));
                }
                state = next;
            }
        }
    }

    @Test
    void fullCeilingsRetainTheOriginalUnobstructedRecess() {
        assertEquals(9, Oikos.COFFERS.size());
        var air = Blocks.AIR.defaultBlockState();
        assertEquals(Mount.NONE, mount(air));
        assertEquals(Mount.NONE, mount(Blocks.STONE.defaultBlockState()));
        for (var block : Oikos.COFFERS) {
            assertEquals(8, block.getStateDefinition().getPossibleStates().size());
            var state = block.defaultBlockState();
            var room = new Room(state, air);
            assertFalse(state.hasBlockEntity());
            assertTrue(state.isFaceSturdy(room, ROOF, Direction.UP));
            assertTrue(PictureLightBlock.supports(state, room, ROOF, Direction.DOWN));
            var recess = Shapes.box(.45, 0, .45, .55, 3/16., .55);
            var slab = Shapes.box(0, 3/16., 0, 1, 1, 1);
            for (var shape : List.of(state.getShape(room, ROOF), state.getCollisionShape(room, ROOF))) {
                assertFalse(Shapes.joinIsNotEmpty(recess, shape, AND), "empty centre");
                assertFalse(Shapes.joinIsNotEmpty(slab, shape, ONLY_FIRST), "solid deck");
                assertEquals(0, shape.min(Y), "lower rim");
                assertEquals(1, shape.max(Y));
            }
        }
    }

    @Test
    void onlyVerticalChainsAndHangingLanternsNeedPendantMounts() {
        var chain = Blocks.CHAIN.defaultBlockState();
        assertEquals(Mount.PENDANT, mount(chain.setValue(AXIS, Y)));
        assertEquals(Mount.NONE, mount(chain.setValue(AXIS, X)));
        assertEquals(Mount.NONE, mount(chain.setValue(AXIS, Z)));
        for (var lantern : List.of(Blocks.LANTERN, Blocks.SOUL_LANTERN)) {
            assertEquals(Mount.PENDANT, mount(lantern.defaultBlockState().setValue(HANGING, true)));
            assertEquals(Mount.NONE, mount(lantern.defaultBlockState().setValue(HANGING, false)));
        }
    }

    @Test
    void fittingsSeatOnTheDeckOrBridgeTheRimWithoutWoodenConnectors() {
        var air = Blocks.AIR.defaultBlockState();
        // Check every finish at full depth and the shared seat at every layer.
        for (var block : Oikos.COFFERS) for (int n = block == Oikos.COFFERS.get(0) ? 1 : 8; n <= 8; n++) {
            var ceiling = block.defaultBlockState().setValue(LAYERS, n);
            var empty = ceiling.getShape(new Room(ceiling, air), ROOF);
            for (var light : Oikos.LIGHTS) {
                for (var state : light.getStateDefinition().getPossibleStates()) {
                    var room = new Room(ceiling, state);
                    assertEquals(Mount.NONE, mount(state));
                    assertSame(empty, ceiling.getShape(room, ROOF));
                    assertSame(empty, ceiling.getCollisionShape(room, ROOF));
                    var fixture = light.fixture();
                    if (fixture.mount != LightFixture.Mount.CEILING) continue;
                    var flat = new Room(Blocks.STONE.defaultBlockState(), state);
                    var original = state.getShape(flat, LAMP);
                    var fitting = state.getShape(room, LAMP);
                    assertTrue(fitting.toAabbs().size() <= 50, state::toString);
                    boolean attached = !state.hasProperty(PART) || state.getValue(PART) == Part.SINGLE || state.getValue(PART) == Part.TOP;
                    boolean bridge = !fixture.pendant() && PictureLightBlock.large(state);
                    double seat = bridge ? CofferedCeilingBlock.rim(n) : CofferedCeilingBlock.deck(n);
                    double rise = fixture.pendant() ? 0 : seat;
                    assertEquals(original.min(Y) + rise, fitting.min(Y), 1e-8);
                    assertEquals(PictureLightBlock.source(flat, LAMP, state).y + rise,
                            PictureLightBlock.source(room, LAMP, state).y, 1e-8);
                    if (!attached) {
                        assertSame(original, fitting);
                        continue;
                    }
                    assertEquals(1, original.max(Y));
                    assertEquals(1 + seat, fitting.max(Y));
                    var point = Vec3.atBottomCenterOf(ROOF).add(0, seat, 0);
                    var hit = new BlockHitResult(point, Direction.DOWN, LAMP, false);
                    var use = DoorTargeting.interactionHit(room, hit);
                    assertEquals(LAMP, use.getBlockPos());
                    assertTrue(Math.abs(use.getLocation().y - LAMP.getY() - .5) < 1);
                    assertSame(use, DoorTargeting.interactionHit(room, use));
                    var raised = fitting.move(0, -1, 0);
                    assertFalse(Shapes.joinIsNotEmpty(empty, raised, AND), state::toString);
                    assertTrue(Shapes.joinIsNotEmpty(empty, raised.move(0, 1/1024., 0), AND), state::toString);
                    assertTrue(state.updateShape(Direction.UP, air, null, LAMP, ROOF).isAir());
                }
            }
        }
    }

    @Test
    void bothWoodsResolveEachProfileAndExternalMounts() throws IOException {
        for (var wood : Oikos.WOODS) for (var style : List.of("modern", "georgian", "gothic")) {
            var name = wood + "_" + style + "_coffered_ceiling";
            var id = ResourceLocation.fromNamespaceAndPath("oikos", name);
            var block = BuiltInRegistries.BLOCK.get(id);
            assertTrue(Oikos.COFFERS.contains(block), name);
            assertSame(block, assertInstanceOf(BlockItem.class, BuiltInRegistries.ITEM.get(id)).getBlock());
            try (var reader = resource("/assets/oikos/blockstates/" + name + ".json")) {
                var variants = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("variants");
                assertEquals(Set.of(""), variants.keySet());
                assertEquals("oikos:block/" + name, variants.getAsJsonObject("").get("model").getAsString());
            }
            var item = read(ResourceLocation.fromNamespaceAndPath("oikos", "item/" + name));
            assertTrue(item.getDependencies().contains(ResourceLocation.fromNamespaceAndPath("oikos", "block/" + name)));
            var woodTexture = ResourceLocation.fromNamespaceAndPath("oikos", "block/" + wood + "/0");
            var inlay = ResourceLocation.fromNamespaceAndPath("oikos", wood.equals("oak") ? "block/walnut/0" : "block/oak/0");
            for (var mount : Mount.values()) {
                var model = read(ResourceLocation.fromNamespaceAndPath("oikos", "block/" + name + mount.suffix));
                model.resolveParents(CofferedCeilingTest::read);
                assertFalse(model.getElements().isEmpty(), model.name);
                assertEquals(woodTexture, model.getMaterial("particle").texture(), model.name);
                var parts = model.getElements();
                assertEquals(0, parts.stream().mapToDouble(e -> e.from.y).min().orElseThrow(), model.name);
                assertEquals(mount == Mount.NONE ? 16 : 3,
                        parts.stream().mapToDouble(e -> e.to.y).max().orElseThrow(), model.name);
                for (var part : parts) for (var face : part.faces.values()) {
                    var texture = model.getMaterial(face.texture()).texture();
                    assertEquals(face.texture().equals("#inlay") ? inlay : woodTexture, texture, model.name);
                }
            }
        }
    }

    private static BlockModel read(ResourceLocation id) {
        try (var input = resource("/assets/" + id.getNamespace() + "/models/" + id.getPath() + ".json")) {
            var model = BlockModel.fromStream(input);
            model.name = id.toString();
            return model;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static InputStreamReader resource(String path) {
        var input = CofferedCeilingTest.class.getClassLoader().getResourceAsStream(path.substring(1));
        assertNotNull(input, path);
        return new InputStreamReader(input, StandardCharsets.UTF_8);
    }

    private record Room(BlockState ceiling, BlockState lamp) implements BlockGetter {
        public int getMinBuildHeight() { return -64; }
        public int getHeight() { return 384; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        public BlockState getBlockState(BlockPos pos) {
            if (ROOF.equals(pos)) return ceiling;
            return LAMP.equals(pos) ? lamp : Blocks.AIR.defaultBlockState();
        }
    }
}

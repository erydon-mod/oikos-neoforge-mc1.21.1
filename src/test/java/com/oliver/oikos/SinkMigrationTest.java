package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.NbtOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.oliver.oikos.BathroomBlock.*;
import static org.junit.jupiter.api.Assertions.*;

class SinkMigrationTest {
    @BeforeAll static void register() { BookshelfBlockTest.registerFurniture(); }

    @Test void oldPaletteAndStructureStatesRoundTripWithoutExtraRegistryEntries() {
        assertEquals(15, Oikos.BATHROOMS.size());
        for (var sink : Oikos.BATHROOMS) {
            if (sink.fixture() != Fixture.SINK) continue;
            var id = BuiltInRegistries.BLOCK.getKey(sink);
            var old = ResourceLocation.fromNamespaceAndPath("oikos", sink.path().replace("_sink", "_large_sink"));
            assertSame(sink, BuiltInRegistries.BLOCK.get(old));
            assertSame(sink.asItem(), BuiltInRegistries.ITEM.get(old));
            assertFalse(BuiltInRegistries.BLOCK.keySet().contains(old));
            assertFalse(BuiltInRegistries.ITEM.keySet().contains(old));
            for (var facing : Direction.Plane.HORIZONTAL) for (int mask = 0; mask < 12; mask++) {
                boolean large = mask >= 4;
                BlockState owner = sink.defaultBlockState().setValue(FACING, facing)
                        .setValue(ON, (mask & 1) != 0).setValue(PEDESTAL, (mask & 2) != 0)
                        .setValue(LARGE, large).setValue(OFFSET, large ? Offset.RIGHT : Offset.CENTRE);
                for (boolean legacyId : new boolean[]{false, true}) {
                    var tag = NbtUtils.writeBlockState(owner);
                    var props = tag.getCompound("Properties");
                    props.remove("offset");
                    props.putString("secondary", Boolean.toString(mask >= 8));
                    if (legacyId) {
                        props.remove("large");
                        if (large) tag.putString("Name", old.toString());
                        else props.remove("secondary");
                    }
                    var expected = mask >= 8 ? Blocks.AIR.defaultBlockState() : owner;
                    var original = tag.copy();
                    assertSame(expected, NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag));
                    var decoded = BlockState.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
                    assertSame(expected, decoded);
                    assertEquals(original, tag);
                    var saved = (CompoundTag) BlockState.CODEC.encodeStart(NbtOps.INSTANCE, decoded)
                            .getOrThrow();
                    assertEquals(mask >= 8 ? "minecraft:air" : id.toString(), saved.getString("Name"));
                    assertSame(saved, SinkMigration.upgrade(saved));
                }
                for (var offset : Offset.values()) {
                    var current = owner.setValue(OFFSET, offset);
                    var saved = NbtUtils.writeBlockState(current);
                    assertSame(current, NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), saved));
                }
            }
        }
    }
}

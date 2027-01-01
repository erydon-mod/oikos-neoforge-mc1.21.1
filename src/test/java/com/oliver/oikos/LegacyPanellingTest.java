package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.NbtOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LegacyPanellingTest {
    @BeforeAll static void register() { BookshelfBlockTest.registerFurniture(); }

    @Test void oldPaletteEntriesLoadAsEditableSingleWalls() {
        int checked = 0;
        for (String wood : List.of("walnut", "oak", "ebony")) {
            for (String style : List.of("modern", "gothic", "georgian")) {
                String id = "oikos:" + wood + "_" + style + "_panelling";
                for (var growth : Direction.Plane.HORIZONTAL) for (int layers = 1; layers <= 8; layers++) {
                    for (String part : List.of("single", "bottom", "top", "dado", "extra", "middle", "crown")) {
                        for (boolean inlay : style.equals("modern") ? List.of(false) : List.of(false, true)) {
                            checkLegacyEntry(id, growth, layers, part, !style.equals("modern"), inlay);
                            checked++;
                        }
                    }
                }
            }
        }
        assertEquals(3360, checked);
    }

    private static void checkLegacyEntry(String id, Direction growth, int layers, String part,
                                         boolean hasInlay, boolean inlay) {
        // Construct the original palette directly. A round-trip from a new state
        // would include fields that were absent when the single walls were saved.
        var saved = new CompoundTag();
        saved.putString("Name", id);
        var properties = new CompoundTag();
        properties.putString("facing", growth.getSerializedName());
        properties.putString("layers", Integer.toString(layers));
        properties.putString("part", part);
        if (hasInlay) properties.putString("inlay", Boolean.toString(inlay));
        saved.put("Properties", properties);

        var state = BlockState.CODEC.parse(NbtOps.INSTANCE, saved).result().orElseThrow();
        assertSame(state, NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), saved));
        assertEquals(id, BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        assertEquals(growth, state.getValue(PanellingBlock.FACING));
        assertEquals(part, PanellingBlock.storedPart(state).getSerializedName());
        assertEquals(layers, state.getValue(PanellingBlock.LAYERS).intValue());
        assertEquals(hasInlay, state.hasProperty(PanellingBlock.INLAY));
        assertEquals(inlay, PanellingBlock.inlay(state));
        assertFalse(state.getValue(BlockStateProperties.WATERLOGGED));
        int original = PanellingBlock.bit(growth.getOpposite());
        assertEquals(original, PanellingBlock.faceMask(state));

        for (var side : Direction.values()) {
            if (side == growth.getOpposite()) continue;
            int mask = original | PanellingBlock.bit(side);
            var extended = PanellingBlock.withFaces(state, mask);
            assertSame(state.getBlock(), extended.getBlock());
            assertEquals(mask, PanellingBlock.faceMask(extended));
            assertEquals(layers, extended.getValue(PanellingBlock.LAYERS).intValue());
            assertEquals(inlay, PanellingBlock.inlay(extended));
            assertFalse(extended.getValue(BlockStateProperties.WATERLOGGED));
        }
    }
}

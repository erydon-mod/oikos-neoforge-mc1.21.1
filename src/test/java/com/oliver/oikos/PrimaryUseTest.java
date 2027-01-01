package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

class PrimaryUseTest {
    @Test void ordinaryItemsOperateWhileMatchingPartsSneakBuildingAndToolsPassThrough() {
        BookshelfBlockTest.registerFurniture();
        var blocks = new ArrayList<Block>();
        blocks.addAll(Oikos.LIGHTS);
        blocks.addAll(Oikos.BATHROOMS);
        blocks.addAll(Oikos.CHAIRS);
        blocks.addAll(Oikos.PANEL_DOORS);
        blocks.addAll(Oikos.PANELLING);
        blocks.addAll(Oikos.RAILINGS);
        blocks.addAll(Oikos.SWITCHES);
        blocks.addAll(Oikos.WINDOWS.values());
        assertFalse(blocks.isEmpty());
        for (Block block : blocks) {
            var state = block.defaultBlockState();
            var empty = ItemStack.EMPTY;
            var stone = new ItemStack(Items.STONE);
            var same = new ItemStack(block);
            assertFalse(same.isEmpty(), block::toString);
            assertTrue(PrimaryUse.available(state, false, empty, empty));
            assertTrue(PrimaryUse.available(state, false, stone, empty));
            assertTrue(PrimaryUse.available(state, false, new ItemStack(Items.STICK), empty));
            assertFalse(PrimaryUse.available(state, true, stone, empty));
            assertFalse(PrimaryUse.available(state, false, same, empty));
            assertFalse(PrimaryUse.available(state, false, empty, same));
            for (var tool : new net.minecraft.world.item.Item[]{Items.DEBUG_STICK, Items.BUCKET, Items.WATER_BUCKET}) {
                assertFalse(PrimaryUse.available(state, false, new ItemStack(tool), empty));
                assertFalse(PrimaryUse.available(state, false, empty, new ItemStack(tool)));
            }
        }
    }
}

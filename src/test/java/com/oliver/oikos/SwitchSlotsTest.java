package com.oliver.oikos;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static com.oliver.oikos.SwitchSlots.*;
import static org.junit.jupiter.api.Assertions.*;

class SwitchSlotsTest {
    private static final net.minecraft.core.HolderLookup.Provider REGISTRIES = net.minecraft.core.RegistryAccess.EMPTY;
    @BeforeAll
    static void register() {
        BookshelfBlockTest.registerFurniture();
    }

    private Map<Integer, ItemStack> inventory(int extras) {
        var slots = new HashMap<Integer, ItemStack>();
        for (int i = 0; i < 36 + extras; i++) {
            int slot = slotAt(i, extras);
            assertTrue(slot >= 0 && slot < 36 || slot >= 41 && slot < 41 + extras);
            assertNull(slots.put(slot, new ItemStack(Items.OAK_PLANKS, 16)));
        }
        return slots;
    }

    @Test
    void emptyHotbarThenRackThenBackpackBeforeAnyDrop() {
        for (int extras = 0; extras <= 18; extras++) {
            var picker = new SwitchSlots();
            var slots = inventory(extras);
            assertEquals(AUTO, picker.destination(REGISTRIES, AUTO, 0, extras, slots::get));
            int preview = preview(slots.get(1), REGISTRIES);
            slots.put(9, ItemStack.EMPTY);
            if (extras > 0) slots.put(40 + extras, ItemStack.EMPTY);
            slots.put(8, ItemStack.EMPTY);
            assertEquals(8, picker.destination(REGISTRIES, 1, preview, extras, slots::get));
            slots.put(8, new ItemStack(Items.BOOK));
            if (extras > 0) {
                assertEquals(40 + extras, picker.destination(REGISTRIES, 1, preview, extras, slots::get));
                slots.put(40 + extras, new ItemStack(Items.BOOK));
            }
            assertEquals(9, picker.destination(REGISTRIES, 1, preview, extras, slots::get));
        }
    }

    @Test
    void takingASwitchPrefersAnEmptyNativeSlotThenSwapsWithTheSelectedItem() {
        for (int selected = 0; selected < 9; selected++) {
            var slots = inventory(18);
            slots.put(41, ItemStack.EMPTY);
            slots.put(12, ItemStack.EMPTY);
            assertEquals(selected, hotbarTarget(selected, slots::get));
            slots.put(8, ItemStack.EMPTY);
            assertEquals(8, hotbarTarget(selected, slots::get));
            slots.put(0, ItemStack.EMPTY);
            assertEquals(selected == 8 ? 8 : 0, hotbarTarget(selected, slots::get));
        }
        for (int invalid : new int[]{-1, 9, 40, 41}) {
            assertEquals(AUTO, hotbarTarget(invalid, i -> fail("must not read non-hotbar slots")));
        }
    }

    @Test
    void aVacancyOpeningDuringConfirmationBecomesTheActualDestination() {
        var picker = new SwitchSlots();
        var slots = inventory(9);
        assertEquals(AUTO, picker.destination(REGISTRIES, AUTO, 0, 9, slots::get));
        var chosen = slots.get(45);
        slots.put(34, ItemStack.EMPTY);
        assertEquals(34, picker.destination(REGISTRIES, 45, preview(chosen, REGISTRIES), 9, slots::get));
        assertSame(chosen, slots.get(45));
    }

    @Test
    void onlyCurrentlyOfferedSlotsCanBeConfirmed() {
        for (int extras : new int[]{0, 1, 9, 18}) {
            var picker = new SwitchSlots();
            var slots = inventory(extras);
            int preview = preview(slots.get(0), REGISTRIES);
            assertEquals(AUTO, picker.destination(REGISTRIES, 0, preview, extras, slots::get));
            for (int slot : new int[]{-2, -1, 36, 37, 38, 39, 40, 41 + extras, 127}) {
                assertEquals(AUTO, picker.destination(REGISTRIES, slot, preview, extras, slots::get));
            }
            for (int slot : slots.keySet()) assertEquals(slot, picker.destination(REGISTRIES, slot, preview, extras, slots::get));
        }
    }

    @Test
    void changingItemCountNameOrCapacityRequiresNewConfirmation() {
        var picker = new SwitchSlots();
        var slots = inventory(18);
        var stack = slots.get(41);
        int preview = preview(stack, REGISTRIES);
        assertEquals(AUTO, picker.destination(REGISTRIES, AUTO, 0, 18, slots::get));
        stack.setCount(17);
        assertEquals(AUTO, picker.destination(REGISTRIES, 41, preview, 18, slots::get));
        assertEquals(AUTO, picker.destination(REGISTRIES, 41, preview, 18, slots::get), "stale client");
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Library"));
        preview = preview(stack, REGISTRIES);
        assertEquals(AUTO, picker.destination(REGISTRIES, 41, preview, 18, slots::get));
        assertEquals(AUTO, picker.destination(REGISTRIES, 41, preview, 9, slots::get));
        assertEquals(41, picker.destination(REGISTRIES, 41, preview, 9, slots::get));
        assertEquals(AUTO, picker.destination(REGISTRIES, 41, preview, 0, slots::get));
    }
}

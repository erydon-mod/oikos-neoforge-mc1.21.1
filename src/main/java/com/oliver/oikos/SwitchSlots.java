package com.oliver.oikos;

import net.minecraft.world.item.ItemStack;
import net.minecraft.core.HolderLookup;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntFunction;

/** A full-inventory offer belongs to one Creative creation session. The client
 * may name a slot, never an item. Revalidate the proposed stack before dropping it. */
public final class SwitchSlots {
    public static final int AUTO = -1;
    private final Map<Integer, ItemStack> offered = new HashMap<>();

    SwitchSlots() {}

    /** Vanilla hotbar, Lithotheca extension, backpack. Excludes armour and offhand. */
    public static int slotAt(int index, int extras) {
        if (index < 0 || index >= 36 + extras || extras < 0 || extras > SwitchRack.MAX_EXTRA) return AUTO;
        if (index < 9) return index;
        return index < 9 + extras ? SwitchRack.FIRST_EXTRA + index - 9 : index - extras;
    }

    /** Prefer a free native slot for a backpack switch. Only a deliberate
     * Hold action may exchange a stack, using Minecraft's ordinary slot swap. */
    public static int hotbarTarget(int selected, IntFunction<ItemStack> read) {
        if (selected < 0 || selected >= 9) return AUTO;
        if (read.apply(selected).isEmpty()) return selected;
        for (int i = 0; i < 9; i++) if (read.apply(i).isEmpty()) return i;
        return selected;
    }

    // Detect an out-of-date local prediction (including an item with different
    // links). This is only a UI consistency check. The server separately
    // compares the offered stack to the actual inventory, including all NBT.
    public static int preview(ItemStack stack, HolderLookup.Provider registries) {
        return stack.saveOptional(registries).hashCode();
    }

    int destination(HolderLookup.Provider registries, int requested, int preview, int extras, IntFunction<ItemStack> read) {
        // An empty slot always wins, even if it opened while the picker was up.
        for (int i = 0; i < 36 + extras; i++) {
            int slot = slotAt(i, extras);
            if (read.apply(slot).isEmpty()) return slot;
        }
        var previous = offered.get(requested);
        if (previous != null && offered.size() == 36 + extras
                && preview(previous, registries) == preview && ItemStack.matches(previous, read.apply(requested))) {
            return requested;
        }
        offered.clear();
        for (int i = 0; i < 36 + extras; i++) {
            int slot = slotAt(i, extras);
            offered.put(slot, read.apply(slot).copy());
        }
        return AUTO;
    }
}

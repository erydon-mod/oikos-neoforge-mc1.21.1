package com.oliver.oikos;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;

/** Stable switch slot numbers, including Lithotheca's optional Creative hotbar. */
public final class SwitchRack {
    public static final int FIRST_EXTRA = 41, MAX_EXTRA = 18;
    private static final ResourceLocation STATE = ResourceLocation.fromNamespaceAndPath("lithotheca", "rack/state");
    private static final Logger LOG = LoggerFactory.getLogger(SwitchRack.class);
    private static final Api API = Api.load();

    private SwitchRack() {}

    // Lithotheca temporarily parks the ninth hotbar item while holding an extra slot.
    // Its logical slots 9..26 overlap vanilla backpack slots, so keep separate IDs.
    public static int rackIndex(int slot) {
        if (slot == 8) return 8;
        return slot >= FIRST_EXTRA && slot < FIRST_EXTRA + MAX_EXTRA ? 9 + slot - FIRST_EXTRA : -1;
    }

    public static boolean vanillaSlot(int slot) {
        return slot >= 0 && slot < 36 || slot == 40;
    }

    private static boolean enabled(ServerPlayer player) {
        return API != null && player.isCreative() && player.isAlive() && !player.isRemoved()
                && player.containerMenu == player.inventoryMenu && ServerPlayNetworking.canSend(player, STATE);
    }

    public static int extraSlots(ServerPlayer player) {
        if (!enabled(player)) return 0;
        try {
            return API.size(API.of.invoke(null, player));
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("[oikos] Cannot read Lithotheca capacity", e);
            return 0;
        }
    }

    /** Capture the logical item before opening the screen restores the vanilla hotbar. */
    public static int handSlot(ServerPlayer player) {
        var inventory = player.getInventory();
        if (inventory.selected != 8 || !enabled(player)) return inventory.selected;
        try {
            Object rack = API.of.invoke(null, player);
            int selected = (int) API.selected.invoke(rack, inventory);
            if (selected == 8) return 8;
            return selected >= 9 && selected < 9 + API.size(rack) ? FIRST_EXTRA + selected - 9 : -1;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("[oikos] Cannot identify the selected Lithotheca slot", e);
            return -1;
        }
    }

    public static ItemStack stack(ServerPlayer player, int slot) {
        var inventory = player.getInventory();
        int index = rackIndex(slot);
        if (index < 0 || !enabled(player)) return vanillaSlot(slot) ? inventory.getItem(slot) : ItemStack.EMPTY;
        try {
            Object rack = API.of.invoke(null, player);
            if (index >= 9 + API.size(rack)) return ItemStack.EMPTY;
            return (ItemStack) API.stack.invoke(rack, inventory, index);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("[oikos] Cannot read Lithotheca slot {}", index, e);
            return ItemStack.EMPTY;
        }
    }

    public static boolean write(ServerPlayer player, int slot, ItemStack stack) {
        var inventory = player.getInventory();
        int index = rackIndex(slot);
        if (index < 0 || !enabled(player)) {
            if (!vanillaSlot(slot)) return false;
            inventory.setItem(slot, stack);
            inventory.setChanged();
            player.inventoryMenu.broadcastChanges();
            // The Creative catalogue can ignore ordinary container updates
            // if opened just as the server finishes saving. Address the actual
            // backpack slot directly, never a projected hotbar slot.
            if (slot >= 9 && slot < 36) {
                player.connection.send(new ClientboundContainerSetSlotPacket(
                        ClientboundContainerSetSlotPacket.PLAYER_INVENTORY,
                        player.inventoryMenu.getStateId(), slot, stack));
            }
            return true;
        }
        Object rack;
        int selected;
        try {
            rack = API.of.invoke(null, player);
            int limit = 9 + API.size(rack);
            selected = (int) API.selected.invoke(rack, inventory);
            if (index >= limit || selected < 0 || selected >= limit) return false;
            // place accepts the complete stack (including links) and restores the vanilla hotbar.
            API.place.invoke(rack, inventory, index, stack);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("[oikos] Cannot write Lithotheca slot {}", index, e);
            return false;
        }
        try {
            if (selected >= 9) API.select.invoke(rack, inventory, selected);
            API.publish.invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // The write already succeeded. A retry could grant another switch.
            LOG.warn("[oikos] Cannot synchronise Lithotheca after saving a switch", e);
            player.inventoryMenu.broadcastChanges();
        }
        return true;
    }

    private record Api(Method of, Method capacity, Method selected, Method stack, Method place,
                       Method select, Method publish) {
        int size(Object rack) throws ReflectiveOperationException {
            int size = (int) capacity.invoke(rack);
            return size >= 0 && size <= MAX_EXTRA ? size : 0;
        }

        static Api load() {
            if (!FabricLoader.getInstance().isModLoaded("lithotheca")) return null;
            try {
                var rack = Class.forName("com.oliver.lithotheca.rack.RackInventory");
                var network = Class.forName("com.oliver.lithotheca.rack.RackNetworking");
                return new Api(rack.getMethod("of", ServerPlayer.class), method(rack, "capacity"),
                        method(rack, "selected", Inventory.class), method(rack, "stack", Inventory.class, int.class),
                        method(rack, "place", Inventory.class, int.class, ItemStack.class),
                        method(rack, "select", Inventory.class, int.class),
                        network.getMethod("publishState", ServerPlayer.class));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.warn("[oikos] Lithotheca rack integration unavailable", e);
                return null;
            }
        }

        private static Method method(Class<?> type, String name, Class<?>... args) throws NoSuchMethodException {
            var method = type.getDeclaredMethod(name, args);
            method.setAccessible(true);
            return method;
        }
    }
}

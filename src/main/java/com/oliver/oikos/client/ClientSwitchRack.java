package com.oliver.oikos.client;

import com.oliver.oikos.SwitchRack;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;

/** Read the same logical slots as the server, even while the held slot is being restored. */
public final class ClientSwitchRack {
    private static final Logger LOG = LoggerFactory.getLogger(ClientSwitchRack.class);
    private static Api api = Api.load();

    private ClientSwitchRack() {}

    public static int extraSlots() {
        if (api == null) return 0;
        try {
            // ClientRack.capacity() already returns zero outside Creative or without a server rack.
            int size = (int) api.capacity.invoke(null);
            return size >= 0 && size <= SwitchRack.MAX_EXTRA ? size : 0;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("[oikos] Cannot read Lithotheca capacity", e);
            api = null;
            return 0;
        }
    }

    public static ItemStack stack(Inventory inventory, int slot) {
        int index = SwitchRack.rackIndex(slot);
        if (index >= 0 && api != null) {
            try {
                return (ItemStack) api.stack.invoke(null, index);
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.warn("[oikos] Cannot read the Lithotheca hotbar", e);
                api = null;
            }
        }
        return SwitchRack.vanillaSlot(slot) ? inventory.getItem(slot) : ItemStack.EMPTY;
    }

    /** Select before closing the designer. Lithotheca then remembers the new
     * logical choice instead of restoring the slot from before the screen. */
    static boolean select(Minecraft client, int slot) {
        int index = slot >= 0 && slot < 9 ? slot : SwitchRack.rackIndex(slot);
        if (index < 0) return false;
        int extras = extraSlots();
        if (extras > 0) {
            if (index >= 9 + extras) return false;
            try {
                api.select.invoke(null, index);
                return true;
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.warn("[oikos] Cannot select the Lithotheca slot", e);
                return false;
            }
        }
        if (index >= 9) return false;
        client.player.getInventory().selected = index;
        client.player.connection.send(new ServerboundSetCarriedItemPacket(index));
        return true;
    }

    private record Api(Method capacity, Method stack, Method select) {
        static Api load() {
            if (!FabricLoader.getInstance().isModLoaded("lithotheca")) return null;
            try {
                var rack = Class.forName("com.oliver.lithotheca.client.ClientRack");
                return new Api(rack.getMethod("capacity"), rack.getMethod("stack", int.class),
                        rack.getMethod("select", int.class));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.warn("[oikos] Lithotheca rack display unavailable", e);
                return null;
            }
        }
    }
}

package com.oliver.oikos;

import com.oliver.oikos.options.Options;
import net.minecraft.core.registries.Registries;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Register the matching block and item families once on the ordered registry thread. */
@Mod(Oikos.MOD_ID)
public final class OikosNeoForge {
    public OikosNeoForge(IEventBus bus) {
        bus.addListener((RegisterEvent event) -> {
            if (!Registries.BLOCK.equals(event.getRegistryKey())) return;
            new Options().onInitialize();
            new Oikos().onInitialize();
            if (FMLEnvironment.dist == Dist.CLIENT) Client.initialize();
        });
    }

    // Keep screens, key bindings and mesh classes out of the server class loader.
    private static final class Client {
        static void initialize() {
            new com.oliver.oikos.options.OptionsClient().onInitializeClient();
            new com.oliver.oikos.client.RendererNotice().onInitializeClient();
            new com.oliver.oikos.client.OikosClient().onInitializeClient();
        }
    }
}

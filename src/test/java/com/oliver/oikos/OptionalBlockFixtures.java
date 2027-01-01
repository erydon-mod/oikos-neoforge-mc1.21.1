package com.oliver.oikos;

import com.oliver.oikos.client.CorniceLightingTest;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Register foreign state contracts with the test mod before NeoForge freezes the block registry. */
@EventBusSubscriber(modid = Oikos.MOD_ID)
public final class OptionalBlockFixtures {
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void blocks(RegisterEvent event) {
        if (!Registries.BLOCK.equals(event.getRegistryKey())) return;
        SwitchLightsTest.registerFixtures();
        SwitchSurveyTest.registerFixtures();
        StoneArchDoorTest.registerFixtures();
        CorniceLightingTest.registerFixtures();
        SpotlightMountTest.registerFixtures();
        RailingBlockTest.registerFixtures();
        Registry.register(BuiltInRegistries.BLOCK,
                ResourceLocation.fromNamespaceAndPath("erydon", "ceiling_coffered_byzantine_mesh_test"),
                new Block(BlockBehaviour.Properties.of()));
    }
}

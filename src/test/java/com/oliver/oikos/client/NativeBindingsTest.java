package com.oliver.oikos.client;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DebugStickItem;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockCollisions;
import net.fabricmc.loader.api.FabricLoader;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Force the native hooks to transform under NeoForge even in a headless test worker. */
class NativeBindingsTest {
    @Test void commonHooksApplyToTheTargetGame() {
        hook(BlockState.class, "oikos$readOldSinks");
        hook(NbtUtils.class, "oikos$readOldSinks");
        hook(DebugStickItem.class, "oikos$cluster");
        hook(BlockItem.class, "oikos$keepPanelEdit");
        hook(BlockCollisions.class, "oikos$reachTimberStair");
        hook(ServerLevel.class, "oikos$archChanged");
    }

    @Test void clientHooksApplyToTheTargetGame() {
        hook(ClientLevel.class, "oikos$doorChanged");
        hook(GameRenderer.class, "oikos$pickLeaf");
        hook(MultiPlayerGameMode.class, "oikos$useLeaf");
        hook(LevelRenderer.class, "oikos$prioritiseDoorSection");
        hook(ParticleEngine.class, "oikos$breakFurniture");
    }

    @Test void compatibilityHooksMatchTheRequestedFixtures() throws ReflectiveOperationException {
        var loader = FabricLoader.getInstance();
        var requested = Arrays.asList(System.getProperty("oikos.requiredMods", "").split(","));
        for (String id : new String[]{"axiom", "sodium", "iris", "lithium"}) {
            assertEquals(requested.contains(id), loader.isModLoaded(id), id);
        }
        assertEquals(requested.contains("iris"), Arrays.stream(ClientLevel.class.getDeclaredMethods())
                .anyMatch(m -> m.getName().contains("oikos$pictureLightChanged")));
        if (requested.contains("axiom")) {
            hook("com.moulberry.axiom.render.BlockRenderCache", "oikos$useInventoryIcon");
            String packet = "com.moulberry.axiom.packets.AxiomServerboundSetBuffer";
            String handler = packet + "$SetBlockBufferChunkProcessHandler";
            hook(loader.getModContainer("axiom").orElseThrow().findPath(
                    handler.replace('.', '/') + ".class").isPresent() ? handler : packet, "oikos$regroup");
        }
        if (requested.contains("lithium")) {
            hook("net.caffeinemc.mods.lithium.common.entity.movement.ChunkAwareBlockCollisionSweeper", "oikos$reachTimberStair");
        }
        if (requested.contains("iris")) {
            new SofaNormalsTest().compareIrisPacking();
            String iris = "net.irisshaders.iris.";
            hook(iris + "shaderpack.programs.ProgramSet", "oikos$pictureLight");
            hook(iris + "shaderpack.programs.ProgramSource", "oikos$mirrorFragment");
            hook(iris + "uniforms.CommonUniforms", "oikos$pictureLights");
            hook(iris + "gl.program.ProgramSamplers$Builder", "oikos$lightGrid");
            hook(iris + "vertices.sodium.terrain.XHFPTerrainVertex", "oikos$fabricNormal");
            var sharedWater = loader.getModContainer("daedalon").flatMap(mod -> mod.findPath(
                    "com/oliver/daedalon/mixin/client/iris/XHFPTerrainVertexMixin.class"));
            if (sharedWater.isEmpty()) {
                hook(iris + "vertices.sodium.terrain.XHFPTerrainVertex", "oikos$blockId");
                hook(iris + "shaderpack.materialmap.WorldRenderingSettings", "oikos$waterIds");
                hook(iris + "shaderpack.programs.ProgramSource", "oikos$water");
            }
        }
    }

    private static void hook(String name, String method) throws ClassNotFoundException {
        hook(Class.forName(name, false, NativeBindingsTest.class.getClassLoader()), method);
    }

    private static void hook(Class<?> target, String method) {
        assertTrue(Arrays.stream(target.getDeclaredMethods()).anyMatch(m -> m.getName().contains(method)),
                () -> "Missing " + method + " on " + target.getName());
    }
}

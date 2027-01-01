package com.oliver.oikos.client;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

class BasinWaterTest {
    @Test
    void onlyTheTaggedPushUsesTheShaderPacksWaterId() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var ids = new Object2IntOpenHashMap<BlockState>();
        assertEquals(0x0DAF0001, BasinWater.TAG);
        try {
            ids.put(Blocks.WATER.defaultBlockState(), 32000);
            BasinWater.updateMaterial(ids);
            BasinWater.push(() -> assertEquals(32000, BasinWater.materialForQuad()));
            ids.put(Blocks.WATER_CAULDRON.defaultBlockState(), 10049);
            BasinWater.updateMaterial(ids);
            assertThrows(IllegalStateException.class, () -> BasinWater.push(() -> {
                assertEquals(32001, BasinWater.materialForQuad());
                assertEquals(-1, CompletableFuture.supplyAsync(BasinWater::materialForQuad).join().intValue());
                throw new IllegalStateException("aborted mesh");
            }));
            assertEquals(-1, BasinWater.materialForQuad());
            ids.put(Blocks.WATER.defaultBlockState(), 53);
            BasinWater.updateMaterial(ids);
            BasinWater.push(() -> assertEquals(53, BasinWater.materialForQuad()));
        } finally {
            BasinWater.updateMaterial(null);
        }
        BasinWater.push(() -> assertEquals(-1, BasinWater.materialForQuad()));
    }

    private static final String EXACT = "if (mat == 32000) { // Water";
    private static final String RANGE = "if (mat >= 32000) {\n        if (mat < 32004) { // Water";
    private static final String SOURCE = """
            // Complementary Shaders by EminGT
            bool translucentMultCalculated = false;
                if (mat >= 32000) {
                    if (mat < 32004) { // Water
                        // Step 2: Water Normals
                        float waterFog = max0(1.0 - exp(lViewPosDifM * 0.075));
                        color.a *= 0.25 + 0.75 * waterFog;
                        if (mat == 32000) foam();
                    } else if (mat == 30020) { // Nether Portal
                    }
                }
            """;

    @Test
    void onlyRecognisedWaterDispatchesChangeAndOnlyOnce() {
        for (String source : new String[]{SOURCE, SOURCE.replace(RANGE, EXACT)}) {
            String result = BasinWater.fragment("gbuffers_water", source);
            assertTrue(result.contains("if (mat == 32001) waterFog = max(waterFog, 0.48);"));
            assertTrue(result.contains("if (mat == 32000) foam();"));
            assertTrue(result.contains(source == SOURCE ? RANGE : "mat == 32000 || mat == 32001"));
            assertSame(result, BasinWater.fragment("gbuffers_water", result));
            assertSame(source, BasinWater.fragment("shadow", source));
        }
        for (String source : new String[]{SOURCE + SOURCE, SOURCE + EXACT, SOURCE.replace("EminGT", "other"),
                SOURCE.replace("0.25", "0.5"), SOURCE.replace("30020", "31000"), SOURCE.replace(RANGE, "else {")}) {
            assertSame(source, BasinWater.fragment("gbuffers_water", source));
        }
    }
}

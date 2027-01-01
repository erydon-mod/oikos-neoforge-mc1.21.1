package com.oliver.oikos.client;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class PictureLightConflictTest {
    // Minimal independent fixture with the same insertion point in two lighting models.
    private static final String BASE = """
            void DoLighting(vec3 playerPos, vec3 worldGeoNormal) {
                vec3 blockLighting = lightmapXM * blocklightCol;
                blockLighting *= 1.0;
                vec3 finalDiffuse = blockLighting + ambient;
            }
            """;

    @Test
    void keepVoxelLightAndExistingBindingsIntactAcrossPassesAndReloads() {
        for (String pass : List.of("gbuffers_terrain", "gbuffers_terrain_cutout", "gbuffers_block",
                "gbuffers_block_translucent", "gbuffers_entities", "gbuffers_entities_translucent")) {
            String normal = PictureLightShader.adapt(pass, BASE, null);
            assertTrue(normal.contains("oikosLightAt(playerPos, worldGeoNormal, worldGeoNormal)"));
            assertSame(normal, PictureLightShader.adapt(pass, normal, null));
            for (String conflict : List.of("blockLighting += voxelBlockLighting;",
                    "blockLighting = readSurfaceVoxelBlocklight(p, n);",
                    "float oikosLightAt = 0.0;", "float oikosLightGrid = 1.0;",
                    "float oikosFetch;", "float oikosWineStrip;", "float oikosPictureWash;",
                    "float oikosWaxBounds;", "float oikosCandleChange;", "float oikosIntensity;",
                    "float oikosBlocked;", "float oikosSlabs;", "float oikosWallCandle;","float oikosCandleFade;","float oikosCandleResponse;")) {
                String source = BASE.replace("blockLighting *=", conflict + "\n    blockLighting *=");
                assertSame(source, PictureLightShader.adapt(pass, source, null));
            }
            assertEquals(normal, PictureLightShader.adapt(pass, BASE, null));
        }
        assertSame(BASE, PictureLightShader.adapt(null, BASE, null));
    }
}

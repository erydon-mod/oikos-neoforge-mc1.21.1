package com.oliver.oikos.client;

import com.mojang.blaze3d.platform.NativeImage;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BronzeMaterialsTest {
    @Test
    void spotlightRimsUseTheCoverProfilesAndKeepTheBrassTint() {
        assertEquals("block/oikos_metal", BronzeMaterials.classification("oikos", "block/lights/brass"));
        for (var finish : List.of("silver", "black", "white")) {
            String path = "block/lights/" + finish + (finish.equals("silver") ? "" : "_gloss");
            assertEquals("block/cover_" + finish + "_gloss", BronzeMaterials.classification("oikos", path));
            assertNull(BronzeMaterials.classification("oikos", path + "_s"));
            assertNull(BronzeMaterials.classification("erydon", path));
        }
    }

    @Test
    void onlyTheHardwareAndTheLeafCanSelectTheBronzeProfile() throws IOException {
        for (String name : List.of("chair/gilt", "cabinet/brass", "door_pull")) {
            assertEquals("block/cover_bronze_gloss", BronzeMaterials.classification("oikos", "block/" + name));
            checkMask(name, false);
        }
        for (String binding : List.of("leather", "alum_tawed")) {
            int count = binding.equals("leather") ? 12 : 24;
            for (int i = 0; i < count; i++) {
                String name = binding + "/" + i;
                assertEquals("block/oikos_block_bronzetrim", BronzeMaterials.classification("oikos", "block/" + name));
                checkMask(name, true);
            }
        }
        for (String name : List.of("cabinet/palette", "walnut/3", "oak/7", "leather/0_s", "chair/gilt_n",
                "cabinet/brass_n", "alum_tawed/other", "door_pull_s")) {
            assertNull(BronzeMaterials.classification("oikos", "block/" + name));
        }
        for (String namespace : List.of("erydon", "themelios", "minecraft", "other")) {
            assertNull(BronzeMaterials.classification(namespace, "block/door_pull"));
            assertNull(BronzeMaterials.classification(namespace, "block/leather/0"));
        }
    }

    @Test
    void onlyBookFoilScalesTheErydonCoverageMask() {
        // Include partial coverage from a resource pack and an uncovered texel.
        byte[] mask = {0, 100, (byte) 200, (byte) 255};
        for (String path : List.of("block/leather/0", "block/alum_tawed/23")) {
            var adjusted = BronzeMaterials.adjustBookGilt("oikos", path, mask.clone());
            assertArrayEquals(new byte[] {0, 70, (byte) 140, (byte) 179}, adjusted);
            // ERYDON quantises the mask into six bits in the deferred buffer.
            assertEquals(.70, Math.round((adjusted[3] & 255) * 63.0 / 255) / 63.0, .005);
            assertArrayEquals(mask, BronzeMaterials.adjustBookGilt("erydon", path, mask.clone()));
        }
        for (String path : List.of("block/chair/gilt", "block/cabinet/brass", "block/door_pull",
                "block/lights/bronze", "block/leather/0_s", "block/alum_tawed/other")) {
            assertArrayEquals(mask, BronzeMaterials.adjustBookGilt("oikos", path, mask.clone()));
        }
    }

    private void checkMask(String name, boolean embedded) throws IOException {
        String base = "/assets/oikos/textures/block/" + name;
        try (var albedo = NativeImage.read(getClass().getResourceAsStream(base + ".png"));
             var specular = NativeImage.read(getClass().getResourceAsStream(base + "_s.png"))) {
            int[] pigment = albedo.getPixelsRGBA(), spec = specular.getPixelsRGBA();
            int count = 0;
            for (int i = 0; i < spec.length; i++) {
                if (((spec[i] >>> 8) & 255) < 230) continue;
                assertEquals(0xff1da0e5, pigment[i], name);
                assertEquals(embedded ? 0xff00ffd5 : 0xff00ffff, spec[i], name);
                if (embedded) assertEquals(.70, Math.pow((spec[i] & 255) / 255.0, 2), .005, name);
                count++;
            }
            assertTrue(count > 0);
            assertEquals(embedded, count < spec.length, name);
        }
    }
}

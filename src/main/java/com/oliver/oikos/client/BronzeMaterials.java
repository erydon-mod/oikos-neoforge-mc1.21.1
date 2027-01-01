package com.oliver.oikos.client;

import com.oliver.oikos.Oikos;

import java.util.regex.Pattern;

/** Oikos sprites that can participate in ERYDON's metal atlas, at atlas upload only. */
public final class BronzeMaterials {
    private static final Pattern BINDING = Pattern.compile("block/(?:leather|alum_tawed)/[0-9]+");

    private BronzeMaterials() {}

    /** Scale ERYDON's fresh sprite mask once, before it builds the filtered mip levels. */
    public static byte[] adjustBookGilt(String namespace, String path, byte[] coverage) {
        if (Oikos.MOD_ID.equals(namespace) && BINDING.matcher(path).matches()) {
            // LabPBR green >= 230 is a material category, not a continuous
            // metal amount. Scale the mask to 70% without changing that code.
            for (int i = 0; i < coverage.length; i++) {
                coverage[i] = (byte) (((coverage[i] & 255) * 7 + 5) / 10);
            }
        }
        return coverage;
    }

    public static String classification(String namespace, String path) {
        if (!Oikos.MOD_ID.equals(namespace)) return null;
        return switch (path) {
            case "block/cabinet/brass", "block/chair/gilt", "block/door_pull",
                    "block/lights/bronze" -> "block/cover_bronze_gloss";
            case "block/lights/silver" -> "block/cover_silver_gloss";
            case "block/lights/black_gloss" -> "block/cover_black_gloss";
            case "block/lights/white_gloss" -> "block/cover_white_gloss";
            // Preserve the authored tint of brass, patinated bronze and forged iron.
            case "block/lights/brass", "block/lights/dark", "block/lights/antique",
                    "block/lights/iron" -> "block/oikos_metal";
            // Embedded leaf uses the original per-pixel specular mask, just like a bronze inlay.
            default -> BINDING.matcher(path).matches() ? "block/oikos_block_bronzetrim" : null;
        };
    }
}

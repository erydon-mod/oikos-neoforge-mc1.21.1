package com.oliver.oikos;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.fabricmc.loader.api.metadata.ModMetadata;

import java.util.List;

/** Same generation contract as ERYDON. All other Collection mods remain optional. */
final class FamilyCompatibility {
    private static final String KEY = "erydon:family_compatibility_generation";

    private FamilyCompatibility() {}

    static void check() {
        FabricLoader loader = FabricLoader.getInstance();
        int expected = generation(loader.getModContainer(Oikos.MOD_ID).orElseThrow().getMetadata());
        for (String id : List.of("erydon", "themelios", "erydon_themelios", "daedalon")) {
            loader.getModContainer(id).ifPresent(mod -> {
                int actual = generation(mod.getMetadata());
                if (actual != expected) {
                    throw new IllegalStateException("ERYDON Oikos requires compat" + expected
                            + " but " + mod.getMetadata().getName() + " uses compat" + actual + ".");
                }
            });
        }
    }

    private static int generation(ModMetadata metadata) {
        CustomValue value = metadata.getCustomValue(KEY);
        if (value != null && value.getType() == CustomValue.CvType.NUMBER) {
            Number number = value.getAsNumber();
            int generation = number.intValue();
            if (generation > 0 && generation == number.doubleValue()) {
                return generation;
            }
        }
        throw new IllegalStateException(metadata.getName() + " needs a valid " + KEY + " for ERYDON Oikos.");
    }
}

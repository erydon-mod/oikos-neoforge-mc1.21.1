package com.oliver.oikos.client;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;

/** Daedalon's stationary surface convention, for clients without its terrain bridge. */
public final class BasinWater {
    public static final int TAG = 0x0DAF0001;
    private static final ThreadLocal<Short> PENDING = new ThreadLocal<>();
    private static volatile short material = -1;

    private BasinWater() {}

    public static void updateMaterial(Object2IntMap<BlockState> ids) {
        int water = ids == null ? -1 : ids.getOrDefault(Fluids.WATER.defaultFluidState().createLegacyBlock(), -1);
        // Complementary reserves 32001 for cauldron water with no vertex wave.
        material = (short) (water == 32000 && ids.getOrDefault(Blocks.WATER_CAULDRON.defaultBlockState(), -1) == 10049
                ? 32001 : water);
    }

    // Sodium calls the Iris encoder synchronously while buffering a tagged quad.
    public static void push(Runnable write) {
        var previous = PENDING.get();
        PENDING.set(material);
        try {
            write.run();
        } finally {
            PENDING.set(previous);
        }
    }

    public static short materialForQuad() {
        Short id = PENDING.get();
        return id == null ? -1 : id;
    }

    private static final String EXACT = "if (mat == 32000) { // Water";
    private static final String RANGE = "if (mat >= 32000) {\n        if (mat < 32004) { // Water";
    private static final String FOG = "float waterFog = max0(1.0 - exp(lViewPosDifM * 0.075));";
    private static final String FLOOR = "if (mat == 32001) waterFog = max(waterFog, 0.48);";

    /** Adapt only known Complementary water branches in memory. Leave open-water foam and waves alone. */
    public static String fragment(String program, String source) {
        if (!"gbuffers_water".equals(program) || !source.contains("Complementary Shaders by EminGT")
                || !source.contains("Step 2: Water Normals") || !source.contains("translucentMultCalculated")
                || source.contains(FLOOR)) return source;
        boolean ranged = source.contains(RANGE);
        String branch = ranged ? RANGE : EXACT;
        int start = source.indexOf(branch);
        if (start < 0 || start != source.lastIndexOf(branch) || ranged && source.contains(EXACT)) return source;
        int fog = source.indexOf(FOG);
        int after = fog + FOG.length();
        boolean uniqueFog = fog > start && fog == source.lastIndexOf(FOG);
        if (ranged) {
            // r5.8.1 already includes the stationary ID. Raise just its shallow-water opacity.
            if (!uniqueFog || fog >= source.indexOf("} else if (mat == 30020) { // Nether Portal", start)
                    || !source.startsWith("\n            color.a *= 0.25 + 0.75 * waterFog;", after)) return source;
        }
        if (uniqueFog) {
            String indent = ranged ? "\n            " : "\n                ";
            source = source.substring(0, after) + indent + FLOOR + source.substring(after);
        }
        return ranged ? source : source.replace(EXACT, "if (mat == 32000 || mat == 32001) { // Water");
    }
}

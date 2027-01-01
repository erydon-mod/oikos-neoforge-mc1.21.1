package com.oliver.oikos.client;

import com.oliver.oikos.BathroomBlock;
import com.oliver.oikos.ChairBlock;
import com.oliver.oikos.DressingTableBlock;
import com.oliver.oikos.FourPosterBedBlock;
import com.oliver.oikos.Oikos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Sample the entire outline once, independent of how many boxes make up a carving. */
public final class BreakParticles {
    private BreakParticles() {}

    public static boolean handles(BlockState state) {
        return Oikos.MOD_ID.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace());
    }

    @FunctionalInterface
    public interface Sample {
        void accept(double x, double y, double z, double vx, double vy, double vz);
    }

    public static void emit(BlockState state, VoxelShape outline, Sample sample) {
        if (outline.isEmpty()) return;
        var bounds = outline.bounds();
        double dx = bounds.getXsize(), dy = bounds.getYsize(), dz = bounds.getZsize();
        // Two samples per axis give each half of a paired fixture eight particles.
        // Single-block furniture can afford four along its longest axis (2 x 2 x 4).
        int nx = 2, ny = 2, nz = 2;
        if (state.getBlock() instanceof FourPosterBedBlock) {
            // Six cells break together per bed place.
            nx = nz = 1;
        } else if (!(state.getBlock() instanceof ChairBlock || state.getBlock() instanceof DressingTableBlock
                || state.getBlock() instanceof BathroomBlock && BathroomBlock.isPaired(state))) {
            if (dy >= dx && dy >= dz) ny = 4;
            else if (dx >= dz) nx = 4;
            else nz = 4;
        }
        for (int i = 0; i < nx; i++) {
            double x = (i + .5) / nx;
            for (int j = 0; j < ny; j++) {
                double y = (j + .5) / ny;
                for (int k = 0; k < nz; k++) {
                    double z = (k + .5) / nz;
                    sample.accept(bounds.minX + dx * x, bounds.minY + dy * y, bounds.minZ + dz * z,
                            x - .5, y - .5, z - .5);
                }
            }
        }
    }
}

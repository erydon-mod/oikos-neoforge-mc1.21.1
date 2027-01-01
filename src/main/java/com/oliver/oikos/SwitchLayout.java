package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Coordinates in 64ths from the block centre, as seen facing the wall. */
public final class SwitchLayout {
    public static final int MAX = 4;
    public static final float LABEL_Y = -12.5f;
    public static final float LABEL_DEPTH = 2f;

    private SwitchLayout() {}

    public static int x(int count, int key) {
        if (count == 1 || count == 3 && key == 2) return 0;
        return (key & 1) == 0 ? -15 : 15;
    }

    public static int y(int count, int key) {
        return count < 3 ? 0 : key < 2 ? 17 : -12;
    }

    // Recessed hits are projected back out of the panel before networking.
    // Only the coordinates parallel to the wall matter for key selection.
    static int pick(BlockState state, BlockHitResult hit) {
        int count = state.getValue(SwitchBlock.COUNT);
        if (count == 1) return 0;
        var front = state.getValue(SwitchBlock.FACING);
        var local = hit.getLocation().subtract(Vec3.atCenterOf(hit.getBlockPos()));
        boolean bottom = count > 2 && local.y < 0;
        if (bottom && count == 3) return 2;
        double right = local.x * front.getStepZ() - local.z * front.getStepX();
        return (bottom ? 2 : 0) + (right > 0 ? 1 : 0);
    }
}

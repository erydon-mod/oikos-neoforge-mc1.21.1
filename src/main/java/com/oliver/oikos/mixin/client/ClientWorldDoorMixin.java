package com.oliver.oikos.mixin.client;

import com.oliver.oikos.BathroomBlock;
import com.oliver.oikos.BookshelfDoorBlock;
import com.oliver.oikos.CabinetBlock;
import com.oliver.oikos.PanellingBlock;
import com.oliver.oikos.SwitchBlock;
import com.oliver.oikos.SofaBlock;
import com.oliver.oikos.WineRackBlock;
import com.oliver.oikos.WindowBlock;
import com.oliver.oikos.SpiralStairBlock;
import com.oliver.oikos.client.BathroomWater;
import com.oliver.oikos.client.DoorAnimations;
import com.oliver.oikos.client.RailingSections;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class ClientWorldDoorMixin {
    // Called on the client thread after the state is installed, before either
    // vanilla or Sodium schedules the changed section for rebuilding.
    @Inject(method = "setBlocksDirty", at = @At("HEAD"))
    private void oikos$doorChanged(BlockPos pos, BlockState before, BlockState after, CallbackInfo ci) {
        if (before.getBlock() instanceof BathroomBlock || after.getBlock() instanceof BathroomBlock) {
            BathroomWater.changed((ClientLevel) (Object) this, pos, after);
            // An offset or intermediate shower panel can share the JSON model.
            if (before != after && after.is(before.getBlock())) {
                Minecraft.getInstance().levelRenderer.setSectionDirty(
                        pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
            }
        }
        // A third seat changes the far end of a pair, even across a section
        // boundary. Silk variants can also share a fallback JSON model.
        if (before != after && (before.getBlock() instanceof SofaBlock || after.getBlock() instanceof SofaBlock)) {
            var renderer = Minecraft.getInstance().levelRenderer;
            int x = pos.getX(), y = pos.getY() >> 4, z = pos.getZ();
            renderer.setSectionDirty(x >> 4, y, z >> 4);
            for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                var end = pos.relative(side, 2);
                if (end.getX() >> 4 != x >> 4 || end.getZ() >> 4 != z >> 4)
                    renderer.setSectionDirty(end.getX() >> 4, y, end.getZ() >> 4);
            }
        }
        RailingSections.changed((ClientLevel) (Object) this, pos, before, after);
        // A return, glazing change or landing can keep the same JSON model.
        // Window heads also read the leaves diagonally below them. A panel
        // arch changes the carving up to two rows away.
        boolean panel = before.getBlock() instanceof PanellingBlock || after.getBlock() instanceof PanellingBlock;
        if (before != after && (panel || before.getBlock() instanceof WindowBlock || after.getBlock() instanceof WindowBlock
                || before.getBlock() instanceof SpiralStairBlock || after.getBlock() instanceof SpiralStairBlock)) {
            var renderer = Minecraft.getInstance().levelRenderer;
            int x = pos.getX(), y = pos.getY(), z = pos.getZ();
            int height = panel ? 2 : 1;
            for (int sx = (x - 1) >> 4; sx <= (x + 1) >> 4; sx++)
                for (int sy = (y - height) >> 4; sy <= (y + height) >> 4; sy++)
                    for (int sz = (z - 1) >> 4; sz <= (z + 1) >> 4; sz++)
                        renderer.setSectionDirty(sx, sy, sz);
        }
        // A change in the number or position of keys can share the same
        // powered/unpowered JSON model. Rebuild the bank in that case too.
        if (before != after && before.getBlock() instanceof SwitchBlock && after.is(before.getBlock())
                && before.getValue(SwitchBlock.PRESSED) == after.getValue(SwitchBlock.PRESSED)) {
            Minecraft.getInstance().levelRenderer.setSectionDirty(
                    pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
        }
        if (before != after && (before.getBlock() instanceof WineRackBlock || after.getBlock() instanceof WineRackBlock)) {
            // A support change can switch the shelf two cells above between display and storage.
            if ((pos.getY() & 15) == 14 && !WineRackBlock.matches(before, after)) {
                Minecraft.getInstance().levelRenderer.setSectionDirty(
                        pos.getX() >> 4, (pos.getY() + 2) >> 4, pos.getZ() >> 4);
            }
        }
        if (BookshelfDoorBlock.isDoor(before) || before.getBlock() instanceof CabinetBlock
                || before.getBlock() instanceof WineRackBlock) {
            DoorAnimations.changed((ClientLevel) (Object) this, pos, before, after);
        }
    }
}

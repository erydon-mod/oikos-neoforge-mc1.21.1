package com.oliver.oikos.client;

import com.oliver.oikos.CabinetBlock;
import com.oliver.oikos.HingeMotion;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.minecraft.world.level.block.state.BlockState;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.MultiBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.mojang.math.Axis;

/** Only moving leaves use entity buffers. Cases and displays stay in terrain. */
final class CabinetRenderer {
    private CabinetRenderer() {}

    static boolean moving(BlockPos pos, BlockState state) {
        return pos != null && state != null && DoorAnimations.movingModel(pos, state) instanceof CabinetModel;
    }

    static HingeMotion transition(BlockState before, BlockState after, HingeMotion previous, long tick) {
        if (!after.is(before.getBlock()) || before.getValue(CabinetBlock.FACING) != after.getValue(CabinetBlock.FACING)
                || before.getValue(CabinetBlock.PART) != after.getValue(CabinetBlock.PART)) return null;
        // Changing the display or inlay preserves an active swing but never starts one.
        boolean open = after.getValue(CabinetBlock.OPEN);
        return before.getValue(CabinetBlock.OPEN) == open ? previous : HingeMotion.begin(tick, open, previous);
    }

    static void draw(CabinetModel model, BlockPos pos, BlockState target, float progress, PoseStack stack,
                     MultiBufferSource consumers, int light) {
        float angle = progress * 92;
        boolean inlay = model.inlay(target);
        leaf(model, model.left, pos, inlay, true, angle, stack, consumers, light);
        leaf(model, model.right, pos, inlay, false, angle, stack, consumers, light);
    }

    static void pose(PoseStack matrices, Direction front, boolean left, float degrees) {
        // Native hinge axes (3.8, 2) and (60.2, 2) are shared by all three fronts.
        pose(matrices, front, left, degrees, 28.2 / 64, 30d / 64);
    }

    static void pose(PoseStack matrices, Direction front, boolean left, float degrees,
                     double halfWidth, double offset) {
        double along = left ? halfWidth : -halfWidth;
        double x = .5 + front.getStepX() * offset - front.getStepZ() * along;
        double z = .5 + front.getStepZ() * offset + front.getStepX() * along;
        matrices.translate(x, 0, z);
        matrices.mulPose(Axis.YP.rotationDegrees(left ? -degrees : degrees));
        matrices.translate(-x, 0, -z);
    }

    private static void leaf(CabinetModel model, Mesh mesh, BlockPos pos, boolean inlay, boolean left,
                             float angle, PoseStack stack, MultiBufferSource consumers, int light) {
        stack.pushPose();
        pose(stack, model.front, left, angle);
        var entry = stack.last();
        // Solid leaves never change layer. A glazed leaf can switch back
        // from translucent, so do not retain its consumer across a switch.
        var solid = model.glazed ? null : consumers.getBuffer(Sheets.solidBlockSheet());
        mesh.forEach(q -> {
            int kind = q.tag();
            if (kind == CabinetMeshes.INLAY && !inlay) return;
            var tile = kind < CabinetMeshes.PALETTE ? model.wood(kind, pos, q.lightFace()) : null;
            var vertices = solid != null ? solid : consumers.getBuffer(kind == CabinetMeshes.GLASS ?
                    Sheets.translucentCullBlockSheet() : Sheets.solidBlockSheet());
            drawQuad(entry, vertices, q, tile, light);
        });
        stack.popPose();
    }

    static void drawQuad(PoseStack.Pose entry, VertexConsumer vertices, QuadView q, TextureAtlasSprite tile, int light) {
        // Moving rack panes use the cabinet palette's crystal island. Retain
        // a proper UV rectangle so shaders can derive the tangent basis.
        boolean crystal = tile != null && q.tag() == CabinetMeshes.GLASS;
        for (int i = 0; i < 4; i++) {
            float u = tile == null ? q.u(i) : tile.getU((crystal ? (i == 1 || i == 2 ? 9.5f : 8.5f) : q.u(i)) / 16f);
            float v = tile == null ? q.v(i) : tile.getV((crystal ? (i < 2 ? 1.5f : .5f) : q.v(i)) / 16f);
            vertices.addVertex(entry.pose(), q.x(i), q.y(i), q.z(i))
                    .setColor(255, 255, 255, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                    .setNormal(entry, q.normalX(i), q.normalY(i), q.normalZ(i));
        }
    }
}

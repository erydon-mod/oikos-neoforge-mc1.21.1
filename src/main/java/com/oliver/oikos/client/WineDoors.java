package com.oliver.oikos.client;

import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;

/** Four hinged leaves shared across woods and tiers. Only the doors leave terrain during a swing. */
final class WineDoors {
    private final Mesh[] closed = new Mesh[4], opened = new Mesh[4];
    private final List<BakedQuad> shutFrame = new ArrayList<>(), openFrame = new ArrayList<>();
    private final List<BakedQuad> shutGlass = new ArrayList<>(), openGlass = new ArrayList<>();
    private final int mask;
    private final Direction front;
    private final TextureAtlasSprite cabinetGlass;

    WineDoors(FurnitureMeshes source, TextureAtlasSprite cabinetGlass, int mask, Direction front) {
        this.mask = mask;
        this.front = front;
        this.cabinetGlass = cabinetGlass;
        for (int i = 0; i < closed.length; i++) {
            closed[i] = source.group("leaf/" + mask + "/" + i)[front.get2DDataValue()];
            var stack = new PoseStack();
            pose(stack, front, mask, i, 1);
            var builder = source.renderer.meshBuilder();
            CabinetMeshes.rotate(closed[i], stack, builder.getEmitter());
            opened[i] = builder.build();
            split(source, closed[i], shutFrame, shutGlass);
            split(source, opened[i], openFrame, openGlass);
        }
    }

    private static void split(FurnitureMeshes source, Mesh mesh, List<BakedQuad> metal, List<BakedQuad> glass) {
        mesh.forEach(q -> {
            if (q.tag() == FurnitureMeshes.GLASS) glass.add(q.toBakedQuad(source.palette));
            else metal.add(q.toBakedQuad(source.brass));
        });
    }

    void emit(boolean open, QuadEmitter out, List<BakedQuad> metal, List<BakedQuad> glass) {
        if (metal == null) {
            for (Mesh leaf : open ? opened : closed) leaf.outputTo(out);
        } else {
            metal.addAll(open ? openFrame : shutFrame);
            glass.addAll(open ? openGlass : shutGlass);
        }
    }

    // Left/right in the asset are both measured from the front. The rear pair
    // opens the other way, about the back of the cell instead of its centre.
    static void pose(PoseStack stack, Direction front, int mask, int leaf, float progress) {
        boolean right = (leaf & 1) != 0, rear = (leaf & 2) != 0;
        double jamb = (mask & (right ? 2 : 1)) != 0 ? .75 : 2.4;
        CabinetRenderer.pose(stack, rear ? front.getOpposite() : front, right == rear,
                progress * 90, (32 - jamb) / 64, rear ? .5 : 0);
    }

    void draw(float progress, PoseStack stack, MultiBufferSource consumers, int light) {
        // Draw all four castings before switching buffers for the two-sided glass.
        // Minecraft discards entity alpha below .1. The matching cabinet crystal
        // (26/255) keeps the pane visible until terrain takes over at 20/255.
        for (int pass = 0; pass < 2; pass++) {
            boolean pane = pass == 1;
            var vertices = consumers.getBuffer(pane ? Sheets.translucentCullBlockSheet()
                    : Sheets.solidBlockSheet());
            for (int i = 0; i < closed.length; i++) {
                stack.pushPose();
                pose(stack, front, mask, i, progress);
                var entry = stack.last();
                closed[i].forEach(q -> {
                    if (pane == (q.tag() == FurnitureMeshes.GLASS)) {
                        CabinetRenderer.drawQuad(entry, vertices, q, pane ? cabinetGlass : null, light);
                    }
                });
                stack.popPose();
            }
        }
    }
}

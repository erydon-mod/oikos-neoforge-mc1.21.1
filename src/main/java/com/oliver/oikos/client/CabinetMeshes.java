package com.oliver.oikos.client;

import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

/** One bake per atlas reload. All woods and heights share each display. */
final class CabinetMeshes extends FurnitureMeshes {
    private static final String ASSET = "/assets/oikos/cabinets/meshes.bin.gz";

    private final Map<Mesh, Mesh> openedLeaves = new ConcurrentHashMap<>();
    private final Map<Mesh, Parts> parts = new ConcurrentHashMap<>();
    private final Mesh[][] closed = new Mesh[10][], open = new Mesh[10][];

    static final int KIND_BITS = 3;
    static final int KIND_MASK = (1 << KIND_BITS) - 1;

    TextureAtlasSprite material(int kind) {
        return kind == BRASS ? brass : palette;
    }

    CabinetMeshes(Renderer renderer, TextureAtlasSprite palette, TextureAtlasSprite brass) {
        super(renderer, ASSET, palette, brass);
        for (int id = 0; id < closed.length; id++) {
            closed[id] = group("display/" + id);
            open[id] = group("detail/" + id);
        }
    }

    // Preserve the closed board's projection face in the upper bits of the
    // tag. An opened leaf should carry its grain with it, even outside the cell.
    Mesh opened(Mesh leaf, Direction front, boolean left) {
        return openedLeaves.computeIfAbsent(leaf, source -> {
            var stack = new PoseStack();
            CabinetRenderer.pose(stack, front, left, 92);
            var builder = renderer.meshBuilder();
            rotate(source, stack, builder.getEmitter());
            return builder.build();
        });
    }

    static void rotate(Mesh source, PoseStack stack, QuadEmitter out) {
        var matrix = stack.last();
        var v = new Vector3f();
        source.forEach(q -> {
            out.copyFrom(q).nominalFace(null);
            if (q.tag() < PALETTE) out.tag(q.tag() | ((q.lightFace().get3DDataValue() + 1) << KIND_BITS));
            for (int i = 0; i < 4; i++) {
                v.set(q.x(i), q.y(i), q.z(i)).mulPosition(matrix.pose());
                out.pos(i, v.x, v.y, v.z);
                v.set(q.normalX(i), q.normalY(i), q.normalZ(i)).mul(matrix.normal());
                out.normal(i, v.x, v.y, v.z);
            }
            out.emit();
        });
    }

    // Only wood needs position-dependent UVs. Cache the remaining vanilla
    // quads, including small brass fittings and the two-sided glazing, once.
    record Parts(Mesh boards, List<BakedQuad> opaque, List<BakedQuad> glass) {}

    Parts parts(Mesh mesh) {
        return parts.computeIfAbsent(mesh, source -> {
            var boards = renderer.meshBuilder();
            var out = boards.getEmitter();
            var opaque = new ArrayList<BakedQuad>();
            var glass = new ArrayList<BakedQuad>();
            source.forEach(q -> {
                int kind = q.tag() & KIND_MASK;
                if (kind < PALETTE) out.copyFrom(q).emit();
                else (kind == GLASS ? glass : opaque).add(q.toBakedQuad(material(kind)));
            });
            return new Parts(boards.build(), List.copyOf(opaque), List.copyOf(glass));
        });
    }

    Mesh display(int id, boolean detailed, Direction facing) {
        return (detailed ? open : closed)[id][facing.get2DDataValue()];
    }
}

package com.oliver.oikos.client;

import com.oliver.oikos.RailingBlock.Layout;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** All three timber finishes share ERYDON's authored posts, flights and arms.
 * Only the wood tile depends on the position at emission time. */
final class GeorgianWallMeshes extends FurnitureMeshes {
    private final Mesh icon;
    private final Mesh[][] flat = new Mesh[2][2];
    private final Mesh[][][] arms = new Mesh[2][6][];
    private final Mesh[][][] branches = new Mesh[4][2][];
    private final Mesh[][] posts = new Mesh[3][];
    private final Mesh[][][] flights = new Mesh[3][2][];
    private final Mesh[][][] transitions = new Mesh[4][2][];
    private final Mesh[] filler;

    GeorgianWallMeshes(Renderer renderer) {
        super(renderer, "/assets/oikos/railings/wall/meshes.bin.gz", null);
        icon = group("wall/icon")[Direction.NORTH.get2DDataValue()];
        for (int half = 0; half < 2; half++) {
            String suffix = half == 0 ? "" : "_half";
            String[] names = {"post","pier","stub","column"};
            for (int i = 0; i < names.length; i++) {
                var pieces = group("wall/" + names[i] + suffix);
                if (i < 2) flat[half][i] = pieces[Direction.NORTH.get2DDataValue()];
                else arms[half][i + 2] = pieces;
            }
            String[] runs = {"side","diagonal","right","left"};
            for (int i = 0; i < runs.length; i++) arms[half][i] = group("wall/" + runs[i] + suffix);
        }
        for (int i = 0; i < 4; i++) {
            String suffix = i == 3 ? "" : Integer.toString(4*(i-1));
            branches[i][0] = group("wall/level" + suffix);
            branches[i][1] = group("wall/corner" + suffix);
            String flight = switch (i) {
                case 0 -> "45_onramp";
                case 1 -> "45_offramp";
                case 2 -> "27_lower_onramp";
                default -> "27_upper_offramp";
            };
            transitions[i][0] = group("wall/" + flight);
            transitions[i][1] = group("wall/" + flight + "_arm");
        }
        for (int i = 0; i < 3; i++) {
            String name = i == 0 ? "27_upper" : i == 1 ? "45" : "27_lower";
            posts[i] = group("wall/pier" + (i == 1 ? "" : Integer.toString(4*(i-1))));
            flights[i][0] = group("wall/" + name);
            flights[i][1] = group("wall/" + name + "_joint");
        }
        filler = group("wall/filler");
    }

    private record Surface(TextureAtlasSprite[] wood, BlockPos pos, QuadEmitter out, SodiumTerrain.Quads result) {
        void emit(Mesh mesh) {
            mesh.forEach(q -> {
                out.copyFrom(q);
                int tag = q.tag();
                int tile = pos == null ? 0 : Synapheia.repeatTileIndex(pos.getX() + (byte)(tag >> 8),
                        pos.getY() + (byte)(tag >> 16), pos.getZ() + (byte)(tag >> 24), q.lightFace());
                TextureAtlasSprite sprite = wood[tile];
                out.tag(0);
                out.spriteBake(sprite, 0);
                if (result == null) out.emit();
                else result.add(out, sprite);
            });
        }
    }

    void emit(Layout layout, TextureAtlasSprite[] wood, BlockPos pos, QuadEmitter out, SodiumTerrain.Quads result) {
        var surface = new Surface(wood, pos, out, result);
        if (layout == null) {
            surface.emit(icon);
            return;
        }
        int up = 0, down = 0;
        for (int i = 0; i < 4; i++) {
            int rise = layout.rise(i);
            if (rise > 0) up |= 1 << i;
            if (rise < 0) down |= 1 << i;
        }
        int incline = up | down;
        int level = layout.arms() & ~incline;
        boolean pier = layout.pier();
        int half = layout.base() == -4 ? 1 : 0;
        int profile = layout.base()/2 + 1;
        int branch = -1;
        if (incline == 0) {
            if (pier) surface.emit(flat[half][1]);
            else if (level != 5 && level != 10 && level != 80 && level != 160) surface.emit(flat[half][0]);
        } else {
            int uphill = Integer.numberOfTrailingZeros(up);
            boolean through = (incline == 5 || incline == 10) && Integer.bitCount(up) == 1
                    && layout.rise(uphill) == -layout.rise(uphill ^ 2);
            if (pier) surface.emit(posts[profile][Direction.NORTH.get2DDataValue()]);
            if (through) {
                surface.emit(flights[profile][pier ? 1 : 0][uphill ^ 2]);
                branch = profile;
            } else {
                boolean shared = level != 0 || Integer.bitCount(incline) > 1;
                if (shared && !pier) surface.emit(flat[0][0]);
                for (int bits = incline; bits != 0; bits &= bits - 1) {
                    int arm = Integer.numberOfTrailingZeros(bits);
                    int rise = layout.rise(arm);
                    int kind = (Math.abs(rise) == 4 ? 2 : 0) + (rise < 0 ? 1 : 0);
                    int front = rise < 0 ? arm : arm ^ 2;
                    surface.emit(transitions[kind][shared ? 1 : 0][front]);
                    if (shared && kind == 3 && (level & ~layout.columns() & 1 << (arm ^ 2)) != 0) {
                        surface.emit(filler[front]);
                    }
                }
                branch = 3;
            }
        }
        for (int bits = level; bits != 0; bits &= bits - 1) {
            int arm = Integer.numberOfTrailingZeros(bits);
            int turn = (arm & 3) ^ 2;
            Mesh[] side;
            if (arm < 4 && pier && (incline == 0 || layout.base() == 0)) side = arms[half][4];
            else if (branch >= 0 && arm < 8) side = branches[branch][arm >> 2];
            else side = arms[half][arm >> 2];
            surface.emit(side[turn]);
            if ((layout.columns() & 1 << arm) != 0) surface.emit(arms[half][5][turn]);
        }
    }
}

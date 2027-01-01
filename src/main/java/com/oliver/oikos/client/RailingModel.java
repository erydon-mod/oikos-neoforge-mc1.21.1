package com.oliver.oikos.client;

import com.oliver.oikos.RailingBlock;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Supplier;

/** A run is assembled from a centre and half-spans. No position or world
 * survives the render call. All cached components belong to one atlas. */
final class RailingModel extends FurnitureModel {
    private final Parts parts;
    private final boolean item;
    private final GeorgianWallMeshes wall;
    private final TextureAtlasSprite[] wood;
    private final List<BakedQuad> icon;

    RailingModel(BakedModel fallback, Parts parts, boolean item) {
        wrapped = fallback;
        this.parts = parts;
        this.item = item;
        wall = null;
        wood = null;
        icon = parts.icon;
    }

    RailingModel(BakedModel fallback, GeorgianWallMeshes wall, TextureAtlasSprite[] wood, boolean item) {
        wrapped = fallback;
        this.parts = null;
        this.item = item;
        this.wall = wall;
        this.wood = wood;
        icon = List.copyOf(bakeWall(null, null));
    }

    private List<BakedQuad> bakeWall(RailingBlock.Layout layout, SodiumTerrain terrain) {
        var quads = new SodiumTerrain.Quads(terrain, 512);
        wall.emit(layout, wood, terrain == null ? null : terrain.pos, quads.editor(wall.renderer), quads);
        return quads;
    }

    @Override public boolean isVanillaAdapter() { return item; }

    @Override public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos,
                                         Supplier<RandomSource> random, RenderContext context) {
        var layout = RailingBlock.layout(world, pos, state);
        if (wall != null) wall.emit(layout, wood, pos, context.getEmitter(), null);
        else parts.draw(layout, footing(layout, world, pos, state), false, context.getEmitter(), null);
    }

    @Override public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
        if (wall != null) wall.emit(null, wood, null, context.getEmitter(), null);
        else parts.draw(RailingBlock.ICON, null, true, context.getEmitter(), null);
    }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        if (side != null) return List.of();
        var terrain = SodiumTerrain.current();
        if (item || terrain == null || state == null) return icon;
        var layout = RailingBlock.layout(terrain.world, terrain.pos, state);
        if (wall != null) return bakeWall(layout, terrain);
        return parts.bake(layout, footing(layout, terrain.world, terrain.pos, state));
    }

    private static Direction footing(RailingBlock.Layout layout, BlockAndTintGetter world, BlockPos pos, BlockState state) {
        // Treads have a flat seat. Only a solid or glazed ERYDON ramp
        // needs the shoe to follow the pitch under the upright.
        if (!layout.bottom() || world == null || pos == null) return null;
        var uphill = state.getValue(RailingBlock.PROFILE).uphill();
        if (uphill == null) return null;
        var support = BuiltInRegistries.BLOCK.getKey(world.getBlockState(pos.below()).getBlock());
        return support.getNamespace().equals("erydon") && support.getPath().contains("_slope") ? uphill : null;
    }

    /** The same part is used at a turn, in a straight run and at a junction.
     * Vanilla quads are only needed for icons, room previews and bare Sodium. */
    private static final class Piece {
        final Mesh mesh;
        private volatile List<BakedQuad> baked;

        Piece(Mesh mesh) { this.mesh = mesh; }

        void draw(QuadEmitter out, List<BakedQuad> quads, TextureAtlasSprite metal) {
            if (out != null) {
                mesh.outputTo(out);
                return;
            }
            var list = baked;
            if (list == null) {
                var result = new ArrayList<BakedQuad>();
                mesh.forEach(q -> result.add(q.toBakedQuad(metal)));
                baked = list = List.copyOf(result);
            }
            quads.addAll(list);
        }
    }

    static final class Parts {
        // 0..15 are the connection bits from RailingBlock. Column stubs
        // and inventory end caps each have four cardinal orientations.
        private static final int COLUMN = 16, POST = 20, BALUSTER = 21, END = 22;
        private static final String[] PROFILES = {"arm", "diagonal", "oblique", "column", "post", "baluster"};
        private static final String[] SECTIONS = {"body", "base", "head", "lower", "upper"};
        private final Renderer renderer;
        private final TextureAtlasSprite metal;
        private final Mesh[][] shapes = new Mesh[PROFILES.length][SECTIONS.length];
        private final Mesh end;
        // Eight mount heights and seventeen possible inclines. Only build the
        // particular pieces used, never a product of all junction masks.
        private final AtomicReferenceArray<Piece> pieces =
                new AtomicReferenceArray<>((END + 4) * 8 * 17 * SECTIONS.length);
        private record Run(RailingBlock.Layout layout, Direction footing) {}
        private final ConcurrentHashMap<Run, List<BakedQuad>> runs = new ConcurrentHashMap<>();
        private final List<BakedQuad> icon;

        Parts(FurnitureMeshes library, String style, TextureAtlasSprite metal) {
            renderer = library.renderer;
            this.metal = metal;
            int north = Direction.NORTH.get2DDataValue();
            for (int i = 0; i < PROFILES.length; i++) {
                for (int j = 0; j < SECTIONS.length; j++) {
                    shapes[i][j] = library.group(style + "/" + PROFILES[i] + "/" + SECTIONS[j])[north];
                }
            }
            end = library.group(style + "/end")[north];
            var quads = new ArrayList<BakedQuad>();
            draw(RailingBlock.ICON, null, true, null, quads);
            icon = List.copyOf(quads);
        }

        List<BakedQuad> bake(RailingBlock.Layout layout, Direction footing) {
            var key = new Run(layout, footing);
            var run = runs.get(key);
            if (run != null) return run;
            var quads = new ArrayList<BakedQuad>();
            draw(layout, footing, false, null, quads);
            // Retain a small number of frequently repeated lists, never
            // an unbounded set of arrangements around complex landings.
            if (runs.size() >= 64) return quads;
            run = List.copyOf(quads);
            runs.putIfAbsent(key, run);
            return run;
        }

        private void draw(RailingBlock.Layout layout, Direction footing, boolean item, QuadEmitter out, List<BakedQuad> quads) {
            int centre = layout.pier() ? POST : BALUSTER;
            // Uprights have no incline. Use the base piece's rise slot
            // for the direction of the ramp, keeping its shaft vertical.
            int pitch = footing == null ? 0 : 1 + footing.get2DDataValue();
            piece(centre, layout.base(), 0, 0).draw(out, quads, metal);
            piece(centre, layout.base(), pitch, layout.bottom() ? 1 : 3).draw(out, quads, metal);
            piece(centre, layout.base(), 0, layout.top() ? 2 : 4).draw(out, quads, metal);
            for (int bits = layout.arms(); bits != 0; bits &= bits - 1) {
                int arm = Integer.numberOfTrailingZeros(bits);
                int bit = 1 << arm;
                int kind = (layout.columns() & bit) != 0 ? COLUMN + arm : arm;
                // Column arms are always level. Use their pitch slot for any
                // extra reach to the thinner shaft of a third-party pillar.
                int pitchOrReach = kind >= COLUMN ? layout.extension(arm) : layout.rise(arm);
                span(kind, layout.base(), pitchOrReach, (layout.below() & bit) == 0,
                        (layout.above() & bit) == 0, out, quads);
                if (item) piece(END + arm, 0, 0, 0).draw(out, quads, metal);
            }
        }

        private void span(int kind, int base, int rise, boolean bottom, boolean top,
                          QuadEmitter out, List<BakedQuad> quads) {
            piece(kind, base, rise, 0).draw(out, quads, metal);
            piece(kind, base, rise, bottom ? 1 : 3).draw(out, quads, metal);
            piece(kind, base, rise, top ? 2 : 4).draw(out, quads, metal);
        }

        private Piece piece(int kind, int base, int rise, int section) {
            int key = ((kind * 8 - base) * 17 + rise + 8) * SECTIONS.length + section;
            var part = pieces.get(key);
            if (part != null) return part;
            synchronized (pieces) {
                part = pieces.get(key);
                if (part == null) {
                    part = orient(kind, base, rise, section);
                    pieces.set(key, part);
                }
            }
            return part;
        }

        private Piece orient(int kind, int base, int rise, int section) {
            int arm = kind >= END ? kind - END : kind >= POST ? 0 : kind >= COLUMN ? kind - COLUMN : kind;
            int profile = kind == BALUSTER ? 5 : kind == POST ? 4 : kind >= COLUMN ? 3
                    : kind >= 8 ? 2 : kind >= 4 ? 1 : 0;
            var source = kind >= END ? end : shapes[profile][section];
            boolean column = kind >= COLUMN && kind < POST;
            int x = RailingBlock.dx(arm), z = RailingBlock.dz(arm);
            float length = (float) Math.hypot(x, z);
            float dx = x / length, dz = z / length;
            var pitch = rise != 0 && (kind == POST || kind == BALUSTER) ? Direction.from2DDataValue(rise - 1) : null;
            var builder = renderer.meshBuilder();
            var out = builder.getEmitter();
            source.forEach(q -> {
                out.copyFrom(q);
                out.nominalFace(null);
                for (int i = 0; i < 4; i++) {
                    float across = q.x(i) - .5f, along = .5f - q.z(i);
                    if (column) along *= (13 + rise) / 13f;
                    // Diagonal lengths are irrational. Meet exactly at the
                    // shared plane despite OIK1's fixed-point rounding.
                    boolean seam = arm >= 4 && Math.abs(along - .5f * length) < .0001f;
                    float px = .5f - dz * across + (seam ? .5f * x : dx * along);
                    float pz = .5f + dx * across + (seam ? .5f * z : dz * along);
                    float fraction = seam ? .5f : along / length;
                    float height = q.y(i) + (base + (column ? 0 : fraction * rise)) * .125f;
                    if (pitch != null) {
                        float offset = across * pitch.getStepX() - along * pitch.getStepZ();
                        float seat = offset * (base == -4 ? 1 : .5f);
                        height = q.y(i) + base * .125f + seat * (1 - q.y(i) / (10f / 64));
                    }
                    out.pos(i, px, height, pz);
                }
                // Project after rotation and shear. Both metals use a single
                // flat LabPBR sprite. Fit the longest arm inside it without
                // clipping the UVs or cutting scrolls at every cell border.
                var face = out.lightFace();
                var n = out.faceNormal();
                for (int i = 0; i < 4; i++) {
                    float u = .3f + .4f * out.x(i), v = .3f + .4f * (out.y(i) - base * .125f);
                    float w = .3f + .4f * out.z(i);
                    out.uv(i, 16 * Synapheia.u(face, u, w), 16 * Synapheia.v(face, v, w));
                    out.normal(i, n.x(), n.y(), n.z());
                }
                out.spriteBake(metal, 0);
                out.emit();
            });
            return new Piece(builder.build());
        }
    }
}

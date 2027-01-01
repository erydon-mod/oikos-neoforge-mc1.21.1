package com.oliver.oikos.client;

import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Independent borders on each exposed plane. Plain timber can complete a run without drawing any trim itself. */
final class FloorInlay {
    static final int TILES = 47;
    private static final int CENTRE = 26;
    // Compatibility for the original 108 floor IDs only. Their cutout
    // textures reveal the world-selected grain on the uncut tread below.
    private static final Pattern LEGACY = Pattern.compile(
            "(oak|walnut|ebony)_(polished|herringbone|basketweave|floorboards)_(modern|gothic|georgian)_(block|layer|stairs)");

    static void requireLegacy(String path, String trim) {
        var match = LEGACY.matcher(path);
        if (!match.matches() || !trim.equals(match.group(1) + "_" + match.group(3))) {
            throw new IllegalArgumentException("Unsupported cutout floor inlay " + path + " (" + trim
                    + "). Fit the border and grain on one surface before registering this design.");
        }
    }

    // Project each upward face into the same 1x1 cell as the 6x6 grain.
    // Corners are NW, NE, SW, SE. Heights and the underside are in eighths.
    private record Floor(String timber, String trim, boolean herringbone, List<PolishedGeometry.Face> treads,
                         int[] top, int[] base, boolean stepped) {
        boolean matches(Floor other) {
            if (other == null) return false;
            if (other.trim != null) return trim.equals(other.trim);
            // The plain basketweave is shared by all three timber finishes.
            return other.timber == null || timber.equals(other.timber);
        }

        boolean joins(Floor other, Edge edge, int dy) {
            return matches(other) && touches(other, edge.a, edge.flip, dy)
                    && (edge.a == edge.b || touches(other, edge.b, edge.flip, dy));
        }

        // A continuous riser can bridge a half-block change. Two flat floors
        // at different levels, or a suspended lip with air below it, cannot.
        private boolean touches(Floor other, int k, int flip, int dy) {
            int opposite = k ^ flip;
            int here = top[k], there = other.top[opposite] + dy*8;
            if (here == there) return true;
            if ((!stepped && !other.stepped) || Math.abs(here-there) > 4) return false;
            return here < there ? other.base[opposite] + dy*8 <= here : base[k] <= there;
        }
    }

    static final class Layouts {
        private final Map<BlockState, Floor> floors = new IdentityHashMap<>();

        void register(BlockState state, String pattern, String trim) {
            var top = new int[4];
            var base = new int[4];
            var treads = new ArrayList<PolishedGeometry.Face>(3);
            for (var face : PolishedGeometry.of(state)) {
                if (face.side().getAxis() != Direction.Axis.Y) continue;
                if (face.side() == Direction.UP) treads.add(face);
                int[] heights = face.side() == Direction.UP ? top : base;
                int x0 = (int) (2 * Math.min(face.a().x(), face.c().x()));
                int z0 = (int) (2 * Math.min(face.a().z(), face.c().z()));
                for (int z = z0; z < 2 * Math.max(face.a().z(), face.c().z()); z++) {
                    for (int x = x0; x < 2 * Math.max(face.a().x(), face.c().x()); x++) {
                        heights[x + 2*z] = (int) (face.a().y() * 8);
                    }
                }
            }
            String finish = trim == null ? pattern : trim;
            int split = finish.indexOf('_');
            String wood = split >= 0 ? finish.substring(0, split) : finish.equals("basketweave") ? null : finish;
            boolean stepped = top[0] != top[1] || top[0] != top[2] || top[0] != top[3];
            floors.put(state, new Floor(wood, trim, pattern.endsWith("_herringbone"),
                    List.copyOf(treads), top, base, stepped));
        }
    }

    // Shared by every substrate, facing and waterlogged state with these
    // treads. A chunk rebuild only selects immutable, previously baked quads.
    static final class Library {
        private final RenderMaterial material;
        private final TextureAtlasSprite[] tiles;
        private final Map<PolishedGeometry.Face, InlayFace> fitted = new HashMap<>();

        private synchronized InlayFace face(PolishedGeometry.Face face) {
            if (face.side() == Direction.UP || face.side() != Direction.DOWN && face.cull() == null) return null;
            return fitted.computeIfAbsent(face, f -> new InlayFace(f, tiles));
        }
        private final Map<List<PolishedGeometry.Face>, List<List<BakedQuad>>> shapes = new HashMap<>();

        Library(Renderer renderer, TextureAtlasSprite[] tiles) {
            material = renderer.materialFinder().blendMode(BlendMode.CUTOUT_MIPPED).find();
            this.tiles = tiles;
        }

        private synchronized List<List<BakedQuad>> variants(List<PolishedGeometry.Face> treads) {
            return shapes.computeIfAbsent(treads, faces -> {
                var result = new ArrayList<List<BakedQuad>>(TILES);
                for (int i = 0; i < TILES; i++) {
                    if (i == CENTRE) {
                        result.add(List.of());
                        continue;
                    }
                    var parts = new ArrayList<BakedQuad>(faces.size());
                    for (var face : faces) parts.add(bake(tiles[i], face));
                    result.add(List.copyOf(parts));
                }
                return List.copyOf(result);
            });
        }

        private static BakedQuad bake(TextureAtlasSprite sprite, PolishedGeometry.Face face) {
            var data = new int[32];
            var corners = new PolishedGeometry.Point[]{face.a(), face.b(), face.c(), face.d()};
            for (int i = 0; i < 4; i++) {
                int v = 8*i;
                var p = corners[i];
                data[v] = Float.floatToRawIntBits(p.x());
                // Existing cutout overlays only. See requireLegacy at registration.
                data[v+1] = Float.floatToRawIntBits(p.y() + 1/1024f);
                data[v+2] = Float.floatToRawIntBits(p.z());
                data[v+3] = -1;
                data[v+4] = Float.floatToRawIntBits(sprite.getU(Synapheia.u(Direction.UP, p.x(), p.z())));
                data[v+5] = Float.floatToRawIntBits(sprite.getV(Synapheia.v(Direction.UP, p.y(), p.z())));
                data[v+7] = 127 << 8;
            }
            return new BakedQuad(data, -1, Direction.UP, sprite, true);
        }
    }

    private final Layouts layouts;
    private final Floor self;
    private final Library library;
    private final List<List<BakedQuad>> variants;
    final Direction cull;
    record Selection(List<BakedQuad> trim, boolean carryHerringbone) {}
    final Selection icon;

    FloorInlay(Layouts layouts, BlockState state, Library library) {
        this.layouts = layouts;
        this.library = library;
        self = layouts.floors.get(state);
        cull = !self.stepped && self.top[0] == 8 ? Direction.UP : null;
        variants = library.variants(self.treads);
        icon = new Selection(variants.get(0), false);
    }

    InlayFace face(PolishedGeometry.Face face) {
        return library.face(face);
    }

    RenderMaterial material() {
        return library.material;
    }

    // ERYDON's projected stair connections, specialised to Oikos top faces.
    // Both ends of a shared edge must meet. A corner tests just its own point.
    private record Edge(int dx, int dz, int a, int b, int flip) {}
    private static final Edge[] RING = {
            new Edge(-1, 0, 0,2,1), new Edge(-1, 1, 2,2,3),
            new Edge( 0, 1, 2,3,2), new Edge( 1, 1, 3,3,3),
            new Edge( 1, 0, 1,3,1), new Edge( 1,-1, 1,1,3),
            new Edge( 0,-1, 0,1,2), new Edge(-1,-1, 0,0,3)
    };

    private Floor neighbour(BlockGetter world, BlockPos pos, BlockPos.MutableBlockPos at, Edge edge) {
        var state = world.getBlockState(at.setWithOffset(pos, edge.dx, 0, edge.dz));
        var level = layouts.floors.get(state);
        // A regular flight changes owner Y at every step. The low half
        // of the next step may sit on a support block or over open space.
        if (self.top[edge.a] == 8 && self.top[edge.b] == 8) {
            var upper = layouts.floors.get(world.getBlockState(at.move(Direction.UP)));
            if (upper != null && upper.stepped) return self.joins(upper, edge, 1) ? upper : null;
        } else if (self.stepped && self.top[edge.a] == 4 && self.top[edge.b] == 4 && state.isAir()) {
            var lower = layouts.floors.get(world.getBlockState(at.move(Direction.DOWN)));
            return self.joins(lower, edge, -1) ? lower : null;
        }
        return self.joins(level, edge, 0) ? level : null;
    }

    // Horizontal corner indices of the left and right ends in texture space.
    private record Ends(int left, int right) {}
    private static final Ends[] ENDS = {null, null, new Ends(1,0), new Ends(2,3), new Ends(0,2), new Ends(3,1)};

    private boolean wallJoin(Floor other, Ends ends, int du, int dy) {
        if (du == 0) {
            return vertical(other, ends.left, ends.left, dy) && vertical(other, ends.right, ends.right, dy);
        }
        int here = du < 0 ? ends.left : ends.right;
        int there = du < 0 ? ends.right : ends.left;
        if (dy != 0) return vertical(other, here, there, dy);
        // Join only when the entire seam meets, never through an air gap or
        // across the step between a suspended layer and the surface below.
        return self.top[here] == other.top[there] && self.base[here] == other.base[there];
    }

    private boolean vertical(Floor other, int here, int there, int dy) {
        return dy > 0 ? self.top[here] == 8 && other.base[there] == 0
                : self.base[here] == 0 && other.top[there] == 8;
    }

    private Floor neighbour(BlockGetter world, BlockPos pos, BlockPos.MutableBlockPos at, Direction side, int index) {
        if (side == Direction.DOWN) {
            // Viewed from below, increasing V points north.
            var edge = RING[(8-index)&7];
            var other = layouts.floors.get(world.getBlockState(at.setWithOffset(pos, edge.dx, 0, edge.dz)));
            return self.matches(other) && self.base[edge.a] == other.base[edge.a ^ edge.flip]
                    && self.base[edge.b] == other.base[edge.b ^ edge.flip] ? other : null;
        }
        var edge = RING[index];
        var other = layouts.floors.get(world.getBlockState(at.setWithOffset(pos,
                edge.dx * side.getStepZ(), -edge.dz, -edge.dx * side.getStepX())));
        return self.matches(other) && wallJoin(other, ENDS[side.ordinal()], edge.dx, -edge.dz) ? other : null;
    }

    record Finish(int tile, boolean carryHerringbone) {}
    private static final Finish ISOLATED = new Finish(0, false);

    Finish finish(BlockGetter world, BlockPos pos, Direction side) {
        if (world == null || pos == null) return ISOLATED;
        var at = new BlockPos.MutableBlockPos();
        int mask = 0;
        // Reuse the connection probes. A corner of a one-block rim only
        // touches the plain field diagonally. Never infer a finish through a
        // gap, a change of timber or a mixture of plain floor patterns.
        boolean herringbone = false, otherFinish = false;
        for (int pass = 0; pass < 2; pass++) {
            for (int i = pass; i < 8; i += 2) {
                if (pass == 1) {
                    int edges = (1 << (i-1)) | (1 << ((i+1) & 7));
                    if ((mask & edges) != edges) continue;
                }
                var adjacent = side == Direction.UP ? neighbour(world, pos, at, RING[i])
                        : neighbour(world, pos, at, side, i);
                if (adjacent == null) continue;
                mask |= 1 << i;
                if (adjacent.trim == null) {
                    if (adjacent.herringbone) herringbone = true;
                    else otherFinish = true;
                }
            }
        }
        int tile = Synapheia.connectedTileIndex(mask);
        return new Finish(tile, tile != CENTRE && herringbone && !otherFinish);
    }

    Selection select(BlockGetter world, BlockPos pos) {
        if (world == null || pos == null) return icon;
        var finish = finish(world, pos, Direction.UP);
        return new Selection(variants.get(finish.tile), finish.carryHerringbone);
    }
}

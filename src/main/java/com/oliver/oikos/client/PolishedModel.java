package com.oliver.oikos.client;

import com.oliver.oikos.client.PolishedGeometry.Face;
import com.oliver.oikos.client.PolishedGeometry.Point;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Supplier;

/** Bake each distinct surface once per wood and tile. Never build geometry during a chunk rebuild. */
final class PolishedModel extends FurnitureModel {
    static final class Library {
        private final TextureAtlasSprite[] grain;
        private final RenderMaterial material;
        private final Map<Face, Surface> surfaces = new HashMap<>();
        private final Map<List<Face>, Shape> shapes = new HashMap<>();

        Library(Renderer renderer, TextureAtlasSprite[] grain) {
            this.grain = grain;
            material = renderer.materialFinder().blendMode(BlendMode.SOLID).find();
        }

        PolishedModel wrap(BakedModel base, BlockState state, boolean item, FloorInlay border, Library field) {
            var faces = PolishedGeometry.of(state);
            var shape = shape(faces);
            var matching = field == null ? null : field.shape(faces);
            var fitted = border == null ? null : faces.stream().map(border::face).toArray(InlayFace[]::new);
            return new PolishedModel(base, material, shape, matching, item, border, fitted);
        }

        private synchronized Shape shape(List<Face> faces) {
            return shapes.computeIfAbsent(faces, key -> new Shape(key.stream()
                    .map(face -> surfaces.computeIfAbsent(face, this::bake)).toList()));
        }

        private Surface bake(Face face) {
            Direction side = face.side();
            int dy = face.below() && side.getAxis().isHorizontal() ? -1 : 0;
            Point[] points = {face.a(), face.b(), face.c(), face.d()};
            Vector3f normal = vector(face.a(), face.b()).cross(vector(face.a(), face.c())).normalize();
            int packed = (Math.round(normal.x * 127) & 255) | (Math.round(normal.y * 127) & 255) << 8
                    | (Math.round(normal.z * 127) & 255) << 16;
            var tiles = new BakedQuad[grain.length];
            for (int tile = 0; tile < grain.length; tile++) {
                var sprite = grain[tile];
                var data = new int[32];
                for (int i = 0; i < 4; i++) {
                    Point p = points[i];
                    int v = 8*i;
                    data[v] = Float.floatToRawIntBits(p.x());
                    data[v+1] = Float.floatToRawIntBits(p.y());
                    data[v+2] = Float.floatToRawIntBits(p.z());
                    data[v+3] = -1;
                    data[v+4] = Float.floatToRawIntBits(sprite.getU(Synapheia.u(side, p.x(), p.z())));
                    data[v+5] = Float.floatToRawIntBits(sprite.getV(Synapheia.v(side, p.y()-dy, p.z())));
                    data[v+7] = packed;
                }
                tiles[tile] = new BakedQuad(data, -1, side, sprite, true);
            }
            return new Surface(side, face.cull(), dy, tiles);
        }

        private static Vector3f vector(Point a, Point b) {
            return new Vector3f(b.x()-a.x(), b.y()-a.y(), b.z()-a.z());
        }
    }

    private record Surface(Direction side, Direction cull, int dy, BakedQuad[] tiles) {
        BakedQuad at(BlockPos pos) {
            return tiles[pos == null ? 0 : Synapheia.repeatTileIndex(pos.getX(), pos.getY()+dy, pos.getZ(), side)];
        }
    }

    private static final class Shape {
        final Surface[] parts, free;
        final List<List<List<BakedQuad>>> sides = new ArrayList<>(6);
        final List<BakedQuad> preview;
        final AtomicReferenceArray<List<BakedQuad>> phases;

        Shape(List<Surface> surfaces) {
            parts = surfaces.toArray(Surface[]::new);
            free = surfaces.stream().filter(s -> s.cull == null).toArray(Surface[]::new);
            preview = general(null);
            phases = free.length == 0 ? null : new AtomicReferenceArray<>(6*6*6);
            for (Direction side : Direction.values()) {
                var group = surfaces.stream().filter(s -> s.cull == side).toList();
                var variants = new ArrayList<List<BakedQuad>>();
                if (!group.isEmpty()) {
                    for (int i = 0; i < Synapheia.TILES; i++) {
                        var quads = new ArrayList<BakedQuad>(group.size());
                        for (var surface : group) quads.add(surface.tiles[i]);
                        variants.add(List.copyOf(quads));
                    }
                }
                sides.add(variants);
            }
        }

        private List<BakedQuad> general(BlockPos pos) {
            var result = new ArrayList<BakedQuad>(free.length);
            for (var surface : free) result.add(surface.at(pos));
            return List.copyOf(result);
        }

        // A side bucket shares a single grain tile. Risers, slopes and
        // edges below the owner can each have their own projection.
        List<BakedQuad> quads(Direction side, BlockPos pos) {
            if (side != null) {
                var group = sides.get(side.ordinal());
                if (group.isEmpty()) return List.of();
                int i = pos == null ? 0 : Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), side);
                return group.get(i);
            }
            if (pos == null || phases == null) return preview;
            int index = Math.floorMod(pos.getX(),6) + 6*Math.floorMod(pos.getY(),6) + 36*Math.floorMod(pos.getZ(),6);
            var cached = phases.get(index);
            if (cached == null) phases.set(index, cached = general(pos));
            return cached;
        }
    }

    private final RenderMaterial material;
    private final Shape shape, matching;
    private final boolean item;
    private final FloorInlay border;
    private final InlayFace[] fitted;

    private PolishedModel(BakedModel base, RenderMaterial material, Shape shape, Shape matching,
                          boolean item, FloorInlay border, InlayFace[] fitted) {
        wrapped = base;
        this.material = material;
        this.shape = shape;
        this.matching = matching;
        this.item = item;
        this.border = border;
        this.fitted = fitted;
    }

    @Override
    public boolean isVanillaAdapter() {
        return item;
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        var terrain = item ? null : SodiumTerrain.current();
        var pos = terrain == null ? null : terrain.pos;
        if (border == null) return shape.quads(side, pos);
        var world = terrain == null ? null : terrain.world;
        var top = side == border.cull || side == Direction.UP && matching != null
                ? border.select(world, pos) : null;
        var result = new ArrayList<BakedQuad>();
        append(result, side, world, pos, top);
        if (side == border.cull && top != null) result.addAll(top.trim());
        return result;
    }

    private List<BakedQuad> fitted(int index, net.minecraft.world.level.BlockGetter world, BlockPos pos,
                                    FloorInlay.Selection top) {
        var surface = shape.parts[index];
        if (fitted[index] == null) {
            var finish = surface.side == Direction.UP && matching != null && top != null && top.carryHerringbone()
                    ? matching : shape;
            return List.of(finish.parts[index].at(pos));
        }
        var finish = border.finish(world, pos, surface.side);
        if (finish.tile() == 26) return List.of(surface.at(pos));
        var field = matching != null && finish.carryHerringbone() ? matching.parts[index] : surface;
        return fitted[index].parts(finish.tile(), field.at(pos).getSprite());
    }

    private void append(List<BakedQuad> result, Direction side, net.minecraft.world.level.BlockGetter world, BlockPos pos,
                        FloorInlay.Selection top) {
        for (int i = 0; i < shape.parts.length; i++) {
            if (shape.parts[i].cull == side) result.addAll(fitted(i, world, pos, top));
        }
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos, Supplier<RandomSource> random,
                               RenderContext context) {
        var out = context.getEmitter();
        var selection = border == null || border.cull != null && context.isFaceCulled(border.cull)
                ? null : border.select(world, pos);
        for (int i = 0; i < shape.parts.length; i++) {
            var surface = shape.parts[i];
            if (surface.cull != null && context.isFaceCulled(surface.cull)) continue;
            if (border == null) out.fromVanilla(surface.at(pos), material, surface.cull).emit();
            else for (var q : fitted(i, world, pos, selection)) out.fromVanilla(q, material, surface.cull).emit();
        }
        if (selection != null) {
            for (var q : selection.trim()) out.fromVanilla(q, border.material(), border.cull).emit();
        }
    }

    @Override
    public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
        var out = context.getEmitter();
        for (int i = 0; i < shape.parts.length; i++) {
            if (border == null) out.fromVanilla(shape.parts[i].tiles[0], material, null).emit();
            else for (var q : fitted(i, null, null, border.icon)) out.fromVanilla(q, material, null).emit();
        }
        if (border != null) for (var q : border.icon.trim()) out.fromVanilla(q, border.material(), null).emit();
    }
}

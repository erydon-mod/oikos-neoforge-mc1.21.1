package com.oliver.oikos.client;

import com.oliver.oikos.CofferedCeilingBlock;
import com.oliver.oikos.CofferedCeilingBlock.Mount;
import com.oliver.oikos.Oikos;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Supplier;

/** Keep the carving and the mounting hardware independent, sharing the same Synapheia tile. */
final class CofferModel extends FurnitureModel {
    private final EnumMap<Mount, List<Group>> parts = new EnumMap<>(Mount.class);
    private final RenderMaterial material;
    private final TextureAtlasSprite[] main, inlay;

    static ResourceLocation part(CofferedCeilingBlock coffer, Mount mount) {
        return ResourceLocation.fromNamespaceAndPath(Oikos.MOD_ID, "block/" + coffer.path() + mount.suffix);
    }

    CofferModel(BakedModel base, CofferedCeilingBlock coffer, ModelBaker baker, Renderer renderer,
                TextureAtlasSprite[] main, TextureAtlasSprite[] inlay) {
        wrapped = base;
        this.main = main;
        this.inlay = inlay;
        material = renderer.materialFinder().find();
        for (var mount : Mount.values()) {
            var model = mount == Mount.NONE ? base : baker.bake(part(coffer, mount), BlockModelRotation.X0_Y0);
            var groups = new ArrayList<Group>();
            if (model != null) {
                collect(model, null, groups);
                for (var side : Direction.values()) collect(model, side, groups);
            }
            parts.put(mount, groups);
        }
    }

    private void collect(BakedModel model, Direction side, List<Group> groups) {
        var faces = new LinkedHashMap<Direction, List<BakedQuad>>();
        for (var quad : model.getQuads(null, side, RandomSource.create(0))) {
            faces.computeIfAbsent(quad.getDirection(), d -> new ArrayList<>()).add(quad);
        }
        faces.forEach((normal, quads) -> groups.add(new Group(normal, side, quads)));
    }

    private final class Group {
        final Direction normal, cull;
        final AtomicReferenceArray<List<BakedQuad>> tiles = new AtomicReferenceArray<>(8 * Synapheia.TILES);

        Group(Direction normal, Direction cull, List<BakedQuad> base) {
            this.normal = normal;
            this.cull = cull;
            tiles.set(0, base);
        }

        List<BakedQuad> at(BlockPos pos, int layers, boolean mount) {
            int tile = pos == null ? 0 : Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), normal);
            int index = (8 - layers) * Synapheia.TILES + tile;
            var result = tiles.get(index);
            if (result == null) {
                result = tiles.get(0).stream().map(q -> fit(q, tile, layers, mount)).toList();
                if (!tiles.compareAndSet(index, null, result)) return tiles.get(index);
            }
            return result;
        }
    }

    // Keep the UVs of mitred mouldings, dentils and rotated inlay instead of projecting a flat face.
    private BakedQuad fit(BakedQuad quad, int tile, int layers, boolean mount) {
        TextureAtlasSprite old = quad.getSprite();
        TextureAtlasSprite next;
        if (old == main[0]) next = main[tile];
        else if (old == inlay[0]) next = inlay[tile];
        else next = old;
        int[] data = quad.getVertices().clone();
        float u = (next.getU1()-next.getU0()) / (old.getU1()-old.getU0());
        float v = (next.getV1()-next.getV0()) / (old.getV1()-old.getV0());
        for (int i = 0; i < data.length; i += data.length / 4) {
            float du = Float.intBitsToFloat(data[i+4]) - old.getU0();
            float dv = Float.intBitsToFloat(data[i+5]) - old.getV0();
            if (layers < 8) {
                float y = Float.intBitsToFloat(data[i+1]);
                // The outer board reaches the fixed ceiling. An external
                // fitting stays put, so lengthen only its timber shaft.
                float target = mount
                        ? y < 1/16f ? y : y + (float)(CofferedCeilingBlock.deck(layers) - CofferedCeilingBlock.RECESS)
                        : y == 1 ? 1 : (float)CofferedCeilingBlock.rim(layers) + (layers == 1 ? y/3 : y);
                data[i+1] = Float.floatToRawIntBits(target);
                if (quad.getDirection().getAxis().isHorizontal()) dv += (y - target) * (old.getV1() - old.getV0());
            }
            data[i+4] = Float.floatToRawIntBits(next.getU0() + du*u);
            data[i+5] = Float.floatToRawIntBits(next.getV0() + dv*v);
        }
        return new BakedQuad(data, quad.getTintIndex(), quad.getDirection(), next, quad.isShade(), quad.hasAmbientOcclusion());
    }

    @Override
    public boolean isVanillaAdapter() { return false; }

    @Override
    public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos, Supplier<RandomSource> random,
                               RenderContext context) {
        var mount = CofferedCeilingBlock.mount(world.getBlockState(pos.below()));
        int layers = state.getValue(CofferedCeilingBlock.LAYERS);
        emit(Mount.NONE, layers, pos, context, null);
        if (mount != Mount.NONE) emit(mount, layers, pos, context, null);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        var terrain = SodiumTerrain.current();
        if (state == null) return wrapped.getQuads(null, side, random);
        int layers = state.getValue(CofferedCeilingBlock.LAYERS);
        if (terrain == null || terrain.world == null) {
            if (layers == 8) return wrapped.getQuads(state, side, random);
            var result = new ArrayList<BakedQuad>();
            for (var group : parts.get(Mount.NONE))
                if (group.cull == side) result.addAll(group.at(null, layers, false));
            return result;
        }
        if (side != null) return List.of();
        var mount = CofferedCeilingBlock.mount(terrain.world.getBlockState(terrain.pos.below()));
        var result = new ArrayList<BakedQuad>(320);
        emit(Mount.NONE, layers, terrain.pos, null, result);
        if (mount != Mount.NONE) emit(mount, layers, terrain.pos, null, result);
        return result;
    }

    private void emit(Mount mount, int layers, BlockPos pos, RenderContext context, List<BakedQuad> result) {
        var groups = parts.get(mount);
        if (result != null) {
            for (var group : groups) result.addAll(group.at(pos, layers, mount != Mount.NONE));
        } else {
            var out = context.getEmitter();
            for (var group : groups) {
                if (group.cull != null && context.isFaceCulled(group.cull)) continue;
                for (var q : group.at(pos, layers, mount != Mount.NONE)) out.fromVanilla(q, material, group.cull).emit();
            }
        }
    }
}

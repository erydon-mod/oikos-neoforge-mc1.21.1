package com.oliver.oikos.client;

import com.oliver.oikos.WineRackBlock;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Three tiers of half-depth racks. Shared frames, bottle groups and two pairs of hinged doors. */
final class WineRackModel extends FurnitureModel {
    private record Fixed(Mesh mesh, BakedQuad[] quads) {
        static Fixed bake(Mesh mesh, TextureAtlasSprite sprite) {
            var quads = new ArrayList<BakedQuad>();
            mesh.forEach(q -> quads.add(q.toBakedQuad(sprite)));
            return new Fixed(mesh, quads.toArray(BakedQuad[]::new));
        }
    }

    static final class Library {
        private final Renderer renderer;
        private static final String[] TIERS = {"lower", "display", "upper"};
        private final Mesh[][][] frames = new Mesh[TIERS.length][16][];
        private final Fixed[][][] bottles = new Fixed[TIERS.length][Synapheia.WINE_LAYOUTS][4];
        private final Fixed[][] strips = new Fixed[32][4];
        private final WineDoors[][] doors = new WineDoors[16][4];

        Library(Renderer renderer, TextureAtlasSprite palette, TextureAtlasSprite glass, CabinetMeshes cabinets, TextureAtlasSprite off, TextureAtlasSprite on) {
            this.renderer = renderer;
            var parts = new FurnitureMeshes(renderer, "/assets/oikos/wine/meshes.bin.gz", palette);
            for (int row = 0; row < TIERS.length; row++) {
                String prefix = TIERS[row];
                for (int mask = 0; mask < 16; mask++) {
                    if (((mask & 4) != 0) == (row > 0)) frames[row][mask] = parts.group(prefix + "/case/" + mask);
                }
                for (int i = 0; i < Synapheia.WINE_LAYOUTS; i++) {
                    var rack = parts.group(prefix + "/wine/" + i);
                    for (int face = 0; face < 4; face++) bottles[row][i][face] = Fixed.bake(rack[face], palette);
                }
            }
            MirrorShader.glass(glass);
            var glazing = new FurnitureMeshes(renderer, "/assets/oikos/wine/glazing/meshes.bin.gz", glass, cabinets.brass);
            var solid = renderer.materialFinder().blendMode(BlendMode.SOLID).find();
            var glow = renderer.materialFinder().blendMode(BlendMode.SOLID).emissive(true)
                    .disableDiffuse(true).ambientOcclusion(TriState.FALSE).find();
            var strip = new FurnitureMeshes(renderer, "/assets/oikos/wine/strips/meshes.bin.gz", null, null,
                    new FurnitureMeshes.Finish(off, solid), new FurnitureMeshes.Finish(on, glow));
            for (int mask = 0; mask < 16; mask++) {
                for (var front : Direction.Plane.HORIZONTAL) {
                    int face = front.get2DDataValue();
                    doors[mask][face] = new WineDoors(glazing, cabinets.palette, mask, front);
                    strips[mask][face] = Fixed.bake(strip.group("off/" + mask)[face], off);
                    strips[mask + 16][face] = Fixed.bake(strip.group("on/" + mask)[face], on);
                }
            }
        }
    }

    private final Library library;
    private final TextureAtlasSprite[] timber;
    private final List<BakedQuad> inventory;

    WineRackModel(BakedModel fallback, Library library, TextureAtlasSprite[] timber, boolean item) {
        wrapped = fallback;
        this.library = library;
        this.timber = timber;
        inventory = item ? List.copyOf(bake(null, null)) : null;
    }

    @Override public boolean isVanillaAdapter() {
        return inventory != null;
    }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        if (side != null) return List.of();
        if (inventory != null) return inventory;
        var terrain = SodiumTerrain.current();
        return terrain != null && terrain.translucent ? terrain.glass : bake(state, terrain);
    }

    private List<BakedQuad> bake(BlockState state, SodiumTerrain terrain) {
        var result = new SodiumTerrain.Quads(terrain, 1024);
        emit(terrain == null ? null : terrain.world, terrain == null ? null : terrain.pos,
                state, result.editor(library.renderer), result, terrain == null ? result : terrain.glass);
        return result;
    }

    @Override public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos,
                                         Supplier<RandomSource> random, RenderContext context) {
        emit(world, pos, state, context.getEmitter(), null, null);
    }

    @Override public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
        emit(null, null, null, context.getEmitter(), null, null);
    }

    private void emit(BlockAndTintGetter world, BlockPos pos, BlockState state, QuadEmitter out,
                      SodiumTerrain.Quads result, List<BakedQuad> glass) {
        Direction front = state == null ? Direction.NORTH : state.getValue(WineRackBlock.FACING);
        int orientation = front.get2DDataValue();
        int mask = Synapheia.wineMask(world, pos, state, front);
        int row = Synapheia.wineTier(world, pos, state, mask);
        boards(library.frames[row][mask][orientation], pos, out, result);
        var bottles = library.bottles[row][Synapheia.wineLayout(pos)][orientation];
        var strip = library.strips[mask + (state != null && state.getValue(WineRackBlock.LIT) ? 16 : 0)][orientation];
        if (result == null) {
            bottles.mesh.outputTo(out);
            strip.mesh.outputTo(out);
        } else {
            for (BakedQuad bottle : bottles.quads) result.add(bottle);
            for (BakedQuad lens : strip.quads) result.add(lens);
        }
        if (pos != null && state != null && DoorAnimations.movingModel(pos, state) instanceof WineRackModel) {
            // The switch editor keeps its preview mesh after the swing ends.
            var terrain = SodiumTerrain.current();
            if (terrain == null || !terrain.preview) return;
        }
        boolean open = state != null && state.getValue(WineRackBlock.OPEN);
        library.doors[mask][orientation].emit(open, out, result, glass);
    }

    void draw(BlockAndTintGetter world, BlockPos pos, BlockState state, float progress, PoseStack stack,
              MultiBufferSource consumers, int light) {
        Direction front = state.getValue(WineRackBlock.FACING);
        int mask = Synapheia.wineMask(world, pos, state, front);
        library.doors[mask][front.get2DDataValue()].draw(progress, stack, consumers, light);
    }

    private void boards(Mesh mesh, BlockPos pos, QuadEmitter out, SodiumTerrain.Quads result) {
        mesh.forEach(q -> {
            TextureAtlasSprite sprite = grain(pos, q.lightFace());
            out.copyFrom(q).spriteBake(sprite, 0);
            if (result == null) out.emit();
            else result.add(out, sprite);
        });
    }

    private TextureAtlasSprite grain(BlockPos pos, Direction face) {
        return timber[pos == null ? 0 : Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), face)];
    }
}

package com.oliver.oikos.client;

import com.oliver.oikos.PanellingBlock;
import com.oliver.oikos.PictureLightBlock;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;

import java.util.List;
import java.util.function.Supplier;

/** A fixed arm and shade, with a turned wall plate chosen from the supporting panel. */
final class PictureLightModel extends FurnitureModel {
    private final FurnitureMeshes shapes;
    private final Direction front;
    private final TextureAtlasSprite lit;
    private final RenderMaterial emitter;
    private final Mesh fitting;
    private final List<BakedQuad> inventory;

    PictureLightModel(BakedModel fallback, FurnitureMeshes shapes, Direction front, boolean item, TextureAtlasSprite lit, boolean large) {
        wrapped = fallback;
        this.shapes = shapes;
        this.front = front;
        this.lit = lit;
        emitter = shapes.renderer.materialFinder().blendMode(BlendMode.SOLID).emissive(true)
                .disableDiffuse(true).ambientOcclusion(TriState.FALSE).find();
        fitting = shapes.group(item ? "icon" : large ? "large" : "fitting")[front.get2DDataValue()];
        inventory = item ? List.copyOf(bake(null, null, true)) : null;
    }

    @Override
    public boolean isVanillaAdapter() {
        return inventory != null;
    }

    @Override
    public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
        draw(fitting, 0, 0, 0, 0, context.getEmitter(), null);
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos,
                               Supplier<RandomSource> random, RenderContext context) {
        emit(world, state, pos, context.getEmitter(), null);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        if (side != null) return List.of();
        if (inventory != null) return inventory;
        return bake(state, SodiumTerrain.current(), false);
    }

    private List<BakedQuad> bake(BlockState state, SodiumTerrain terrain, boolean item) {
        var result = new SodiumTerrain.Quads(terrain, item ? 224 : 1168);
        var out = result.editor(shapes.renderer);
        if (item) draw(fitting, 0, 0, 0, 0, out, result);
        else emit(terrain == null ? null : terrain.world, state, terrain == null ? null : terrain.pos, out, result);
        return result;
    }

    private void emit(BlockAndTintGetter world, BlockState state, BlockPos pos, QuadEmitter out, SodiumTerrain.Quads result) {
        String style = "georgian";
        float inset = 0, back = 0, seat = 0;
        if (world != null && state != null) {
            inset = (float) PictureLightBlock.inset(world, pos, state);
            var wall = world.getBlockState(pos.relative(front.getOpposite()));
            if (wall.getBlock() instanceof PanellingBlock panel && PanellingBlock.panelFace(wall, front) != null) {
                style = panel.style();
                int layers = wall.getValue(PanellingBlock.LAYERS);
                // Span the cuts in the field with a skirt, seating the finished
                // rim on the highest relief under each design's mounting point.
                back = PanellingMeshes.woodRecess(8.2f, layers) + .03f / 64;
                seat = PanellingMeshes.woodRecess(switch (style) {
                    case "modern" -> 8.2f;
                    case "gothic" -> 2.45f;
                    default -> 2.65f;
                }, layers);
            }
        }
        draw(shapes.group(style)[front.get2DDataValue()], inset, seat, back, 0, out, result);
        draw(fitting, inset, 0, 0, (float) PictureLightBlock.extension(state), out, result);
    }

    private void draw(Mesh mesh, float inset, float seat, float back, float extension, QuadEmitter out, SodiumTerrain.Quads result) {
        int dx = front.getStepX(), dz = front.getStepZ();
        mesh.forEach(q -> {
            out.copyFrom(q);
            TextureAtlasSprite sprite = shapes.brass;
            if (q.tag() == FurnitureMeshes.PALETTE) {
                sprite = shapes.palette;
                if (lit != null) {
                    sprite = lit;
                    out.uv(0, 1, 1).uv(1, 15, 1).uv(2, 15, 15).uv(3, 1, 15).spriteBake(lit, 0);
                    out.material(emitter).lightmap(0xf000f0, 0xf000f0, 0xf000f0, 0xf000f0);
                }
            }
            if (inset != 0 || seat != 0 || extension != 0) {
                for (int i = 0; i < 4; i++) {
                    float shift = inset;
                    float d = .5f + (q.x(i) - .5f) * dx + (q.z(i) - .5f) * dz;
                    // Lengthen the centre of the bow, leaving the turned
                    // collars, hood and candle bulbs at their original size.
                    if (extension != 0) shift -= extension * Math.max(0, Math.min(1, (64*d - 10.5f) / 11));
                    if (seat != 0) {
                        // Keep the last ring of the neck fixed on the pivot.
                        if (d < 4.5f / 64) shift += d == 0 ? back : seat;
                    }
                    out.pos(i, q.x(i) - dx * shift, q.y(i), q.z(i) - dz * shift);
                }
            }
            if (result == null) out.emit();
            else result.add(out, sprite);
        });
    }
}

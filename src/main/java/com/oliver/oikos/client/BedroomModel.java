package com.oliver.oikos.client;

import com.oliver.oikos.BedroomFurniture;
import com.oliver.oikos.DressingTableBlock;
import com.oliver.oikos.FourPosterBedBlock;
import com.oliver.oikos.MirrorBlock;
import com.oliver.oikos.PanellingBlock;
import com.oliver.oikos.SilkColour;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/** Each occupied cell emits only its own slice, including at chunk boundaries. */
final class BedroomModel extends FurnitureModel {
    record Key(BedroomFurniture piece, BlockState state) {}

    private static final int FIRST_CLOTH = FurnitureMeshes.BRASS + 7;

    static final class Library {
        // Keep in OIK1 order with tools/bedroom/generate.cjs.
        private static final String[] NAMES = {"linen", "piping", "stitch", "shade", "silver", "bronze"};
        private final FurnitureMeshes shapes;
        private final FurnitureMeshes.Finish[] finishes = new FurnitureMeshes.Finish[NAMES.length + 2 * SilkColour.values().length];

        Library(Renderer renderer, Function<String, TextureAtlasSprite> textures) {
            var solid = renderer.materialFinder().blendMode(BlendMode.SOLID).find();
            for (int i = 0; i < NAMES.length; i++) {
                String name = NAMES[i];
                TextureAtlasSprite sprite = textures.apply(name.equals("bronze") ? "lights/bronze" : "bedroom/" + name);
                if (name.equals("silver")) MirrorShader.silver(sprite);
                finishes[i] = new FurnitureMeshes.Finish(sprite, solid);
            }
            // The bank still encodes cloth/border pairs. Only their parity defines the cut.
            for (var colour : SilkColour.values()) {
                int i = NAMES.length + 2 * colour.ordinal();
                finishes[i] = new FurnitureMeshes.Finish(textures.apply(colour.path(false)), solid);
                finishes[i + 1] = new FurnitureMeshes.Finish(textures.apply(colour.path(true)), solid);
            }
            shapes = new FurnitureMeshes(renderer, "/assets/oikos/bedroom/meshes.bin.gz",
                    null, textures.apply("cabinet/brass"), finishes);
        }

        TextureAtlasSprite sprite(int tag) {
            return tag == FurnitureMeshes.BRASS ? shapes.brass : finishes[tag - FurnitureMeshes.BRASS - 1].sprite();
        }
    }

    private final Library library;
    private final TextureAtlasSprite[] boards, inlay;
    private final Mesh[] parts, returns;
    private final Direction front;
    private final int defaultBedding;
    private final List<BakedQuad> icon;

    BedroomModel(BakedModel fallback, Library library, TextureAtlasSprite[] boards, TextureAtlasSprite[] inlay, Key key) {
        wrapped = fallback;
        this.library = library;
        this.boards = boards;
        this.inlay = inlay;
        var piece = key.piece();
        var state = key.state();
        boolean item = state == null;
        boolean bed = piece instanceof FourPosterBedBlock;
        defaultBedding = bed ? FIRST_CLOTH + 2 * SilkColour.forStyle(piece.style()).ordinal() : 0;
        boolean dresser = piece instanceof DressingTableBlock;
        boolean mirror = piece instanceof MirrorBlock;
        var facing = item ? Direction.NORTH : state.getValue(HorizontalDirectionalBlock.FACING);
        front = bed && !item ? facing.getOpposite() : facing;
        String path = piece.style() + "/" + (bed ? "bed" : dresser ? "vanity" : mirror ? "mirror" : "bedside") + "/";
        var runs = BedroomFurniture.Run.values();
        parts = new Mesh[item ? 1 : mirror ? 16 : runs.length];
        for (int i = 0; i < parts.length; i++) {
            String role;
            if (item) role = "icon";
            else if (mirror) role = Integer.toString(i);
            else if (bed) role = runs[i].mesh + "/"
                    + state.getValue(FourPosterBedBlock.PART).getSerializedName() + "/" + state.getValue(FourPosterBedBlock.SECTION);
            else role = runs[i].mesh;
            parts[i] = library.shapes.group(path + role)[front.get2DDataValue()];
        }
        returns = mirror && !item ? new Mesh[4] : null;
        if (returns != null) for (int i = 0; i < 4; i++) {
            returns[i] = library.shapes.group(path + "return" + i)[front.get2DDataValue()];
        }
        icon = item ? List.copyOf(bake(null, null)) : null;
    }

    @Override
    public boolean isVanillaAdapter() { return icon != null; }

    @Override
    public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
        emit(null, null, null, context.getEmitter(), null);
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos,
                               Supplier<RandomSource> random, RenderContext context) {
        emit(world, state, pos, context.getEmitter(), null);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        if (side != null) return List.of();
        return icon != null ? icon : bake(state, SodiumTerrain.current());
    }

    private List<BakedQuad> bake(BlockState state, SodiumTerrain terrain) {
        var result = new SodiumTerrain.Quads(terrain, 512);
        emit(terrain == null ? null : terrain.world, state, terrain == null ? null : terrain.pos,
                result.editor(library.shapes.renderer), result);
        return result;
    }

    private void emit(BlockAndTintGetter world, BlockState state, BlockPos pos,
                      QuadEmitter out, SodiumTerrain.Quads result) {
        boolean wall = returns != null && world != null && pos != null && state != null;
        int inset = wall ? PanellingBlock.insetEighths(world, pos, front) : 0;
        int mask = wall ? Synapheia.mirrorMask(world, pos, state, front, inset)
                : parts.length == 1 || returns != null ? 0 : BedroomFurniture.run(world, pos, state).ordinal();
        int bedding = state != null && state.getBlock() instanceof FourPosterBedBlock
                ? FIRST_CLOTH + 2 * state.getValue(FourPosterBedBlock.BEDDING).ordinal() : defaultBedding;
        draw(parts[mask], pos, inset, bedding, out, result);
        if (wall) for (int i = 0; i < 4; i++) {
            if (Synapheia.mirrorReturn(world, pos, state, front, inset, mask, i)) {
                draw(returns[i], pos, inset, 0, out, result);
            }
        }
    }

    private void draw(Mesh mesh, BlockPos pos, int inset, int bedding, QuadEmitter out, SodiumTerrain.Quads result) {
        float dx = -front.getStepX() * inset / 8f, dz = -front.getStepZ() * inset / 8f;
        mesh.forEach(q -> {
            out.copyFrom(q);
            TextureAtlasSprite sprite;
            if (q.tag() < FurnitureMeshes.PALETTE) {
                int tile = pos == null ? 0 : Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), q.lightFace());
                sprite = (q.tag() == FurnitureMeshes.INLAY ? inlay : boards)[tile];
                out.spriteBake(sprite, 0);
            } else if (bedding != 0 && q.tag() >= FIRST_CLOTH) {
                // All colourways share the same folded cloth and piping mesh.
                int tag = bedding + (q.tag() - FIRST_CLOTH) % 2;
                sprite = library.sprite(tag);
                if (tag != q.tag()) {
                    out.tag(tag);
                    SilkSprites.remap(q, out, library.sprite(q.tag()), sprite);
                }
            } else {
                sprite = library.sprite(q.tag());
            }
            if (inset > 0) {
                for (int i = 0; i < 4; i++) out.pos(i, q.x(i) + dx, q.y(i), q.z(i) + dz);
            }
            if (result == null) out.emit();
            else result.add(out, sprite);
        });
    }
}

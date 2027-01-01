package com.oliver.oikos.client;

import com.oliver.oikos.CabinetBlock;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;

import java.util.List;
import java.util.function.Supplier;

/** All resting geometry lives in terrain buffers, including opened cases. */
public final class CabinetModel extends FurnitureModel {
    final Direction front;
    final Mesh body, left, right;
    private final Mesh openLeft, openRight;
    final boolean glazed;
    private final TextureAtlasSprite[] wood, contrasting;
    private final CabinetMeshes library;

    CabinetModel(BakedModel fallback, CabinetMeshes library, TextureAtlasSprite[] wood, TextureAtlasSprite[] contrasting,
                 String style, Direction front, CabinetBlock.Part part) {
        wrapped = fallback;
        this.front = front;
        this.library = library;
        this.wood = wood;
        this.contrasting = contrasting;
        glazed = style.equals("glazed");
        String segment = switch (part) {
            case LOWER -> "bottom";
            case UPPER -> "top";
            default -> part.getSerializedName();
        };
        // Only the frames change below the rail. Share the complete
        // original single doors, including the baked open pose.
        String frame = part == CabinetBlock.Part.CROWN ? "top" : segment;
        String doors = switch (part) {
            case BASE, EXTRA -> "single";
            default -> segment;
        };
        body = library.group(style + "/" + frame + "/case")[front.get2DDataValue()];
        left = library.group(style + "/" + doors + "/left")[front.get2DDataValue()];
        right = library.group(style + "/" + doors + "/right")[front.get2DDataValue()];
        openLeft = library.opened(left, front, true);
        openRight = library.opened(right, front, false);
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    boolean inlay(BlockState state) {
        return state == null || CabinetBlock.inlay(state);
    }

    TextureAtlasSprite wood(int kind, BlockPos pos, Direction face) {
        int tile = pos == null ? 0 : Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), face);
        return (kind == CabinetMeshes.INLAY ? contrasting : wood)[tile];
    }

    private TextureAtlasSprite texture(MutableQuadView q, BlockPos pos, boolean inlay) {
        int kind = q.tag() & CabinetMeshes.KIND_MASK;
        int source = q.tag() >>> CabinetMeshes.KIND_BITS;
        q.tag(kind);
        if (kind == CabinetMeshes.INLAY && !inlay) return null;
        if (kind >= CabinetMeshes.PALETTE) return library.material(kind);
        Direction face = source == 0 ? q.lightFace() : Direction.from3DDataValue(source - 1);
        TextureAtlasSprite tile = wood(kind, pos, face);
        q.spriteBake(tile, 0);
        return tile;
    }

    private Mesh display(BlockState state, boolean detailed) {
        return library.display(state == null ? 0 : CabinetBlock.displayId(state), detailed, front);
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos,
                               Supplier<RandomSource> random, RenderContext context) {
        boolean inlay = inlay(state);
        boolean open = state != null && state.getValue(CabinetBlock.OPEN);
        boolean moving = CabinetRenderer.moving(pos, state);
        boolean visible = open || moving || world == null || context.hasTransform() || !context.isFaceCulled(front);
        context.pushTransform(q -> texture(q, pos, inlay) != null);
        try {
            var emitter = context.getEmitter();
            body.outputTo(emitter);
            if (!visible) return;
            if (glazed || open || moving) display(state, open || moving).outputTo(emitter);
            if (!moving) {
                (open ? openLeft : left).outputTo(emitter);
                (open ? openRight : right).outputTo(emitter);
            }
        } finally {
            context.popTransform();
        }
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction face, RandomSource random) {
        if (state == null) return wrapped.getQuads(null, face, random);
        if (face != null) return List.of();
        var terrain = SodiumTerrain.current();
        if (terrain != null && terrain.translucent) return terrain.glass;
        BlockPos pos = terrain == null ? null : terrain.pos;
        boolean open = state.getValue(CabinetBlock.OPEN), inlay = inlay(state);
        boolean moving = CabinetRenderer.moving(pos, state);
        var result = new SodiumTerrain.Quads(terrain, 384);
        var out = result.editor(library.renderer);
        List<BakedQuad> glass = terrain == null ? result : terrain.glass;
        append(body, out, pos, inlay, result, glass);
        // Partial neighbours can leave the recessed front in view. Moving
        // and open leaves can also project beyond the neighbouring cell.
        if (!open && !moving && terrain != null && terrain.world != null && pos != null) {
            var next = pos.relative(front);
            var neighbour = terrain.world.getBlockState(next);
            if (neighbour != null && neighbour.isSolidRender(terrain.world, next)) return result;
        }
        if (glazed || open || moving) append(display(state, open || moving), out, pos, inlay, result, glass);
        if (!moving) {
            // A positionless preview only gets a single solid layer.
            append(open ? openLeft : left, out, pos, inlay, result, terrain == null ? null : glass);
            append(open ? openRight : right, out, pos, inlay, result, terrain == null ? null : glass);
        }
        return result;
    }

    private void append(Mesh mesh, QuadEmitter out, BlockPos pos, boolean inlay,
                        SodiumTerrain.Quads solid, List<BakedQuad> glass) {
        var parts = library.parts(mesh);
        solid.addAll(parts.opaque());
        if (glass != null) glass.addAll(parts.glass());
        parts.boards().forEach(q -> {
            out.copyFrom(q);
            var sprite = texture(out, pos, inlay);
            if (sprite != null) solid.add(out, sprite);
        });
    }
}

package com.oliver.oikos.client;

import com.oliver.oikos.ArchCrown;
import com.oliver.oikos.BookshelfDoorBlock;
import com.oliver.oikos.PanelDoorBlock;
import com.oliver.oikos.PanellingBlock;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.mojang.math.Axis;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;

import java.util.List;
import java.util.function.Supplier;

import static com.oliver.oikos.BookshelfDoorBlock.*;

/** Only the fixed trim remains in the chunk during the seven-tick swing.
 * Stiles, lock rails and fittings turn as one two-sided leaf. */
final class PanelDoorModel extends FurnitureModel {
    private final FurnitureMeshes fittings;
    private final String style;
    private final TextureAtlasSprite[] wood, inlay;

    PanelDoorModel(BakedModel fallback, FurnitureMeshes fittings,
                   String style, TextureAtlasSprite[] wood, TextureAtlasSprite[] inlay) {
        this.wrapped = fallback;
        this.fittings = fittings;
        this.style = style;
        this.wood = wood;
        this.inlay = inlay;
    }

    @Override public boolean isVanillaAdapter() { return false; }

    @Override public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos,
                                         Supplier<RandomSource> random, RenderContext context) {
        emit(world, state, pos, context.getEmitter(), null);
    }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        if (state == null) return wrapped.getQuads(null, side, random);
        if (side != null) return List.of();
        var terrain = SodiumTerrain.current();
        var result = new SodiumTerrain.Quads(terrain, 512);
        emit(terrain == null ? null : terrain.world, state, terrain == null ? null : terrain.pos,
                result.editor(fittings.renderer), result);
        return result;
    }

    private void emit(BlockAndTintGetter world, BlockState state, BlockPos pos, QuadEmitter out, SodiumTerrain.Quads quads) {
        int mask = BookshelfDoorBlock.frameMask(state, world, pos);
        var draw = new Draw(world, state, pos, mask, PanelDoorBlock.rim(world, pos, state, mask),
                PanelDoorBlock.depth(world, pos, state), out, quads);
        boolean top = (mask & TOP) != 0;
        if (draw.fitted && draw.crown != null && draw.crown.solid()) return;
        if (top && !draw.fitted) draw.trim("lintel");
        if ((mask & LEFT) != 0) draw.trim(top && !draw.fitted ? "left60" : "left64");
        if ((mask & RIGHT) != 0) draw.trim(top && !draw.fitted ? "right60" : "right64");
        if (pos != null && DoorAnimations.movingModel(pos, state) == this) return;
        if (!state.getValue(OPEN) || (mask & (LEFT | RIGHT)) != 0) draw.leaf(state.getValue(OPEN));
    }

    Mesh movingLeaf(BlockGetter world, BlockState state, BlockPos pos, int mask, int rim, int depth) {
        var builder = fittings.renderer.meshBuilder();
        new Draw(world, state, pos, mask, rim, depth, builder.getEmitter(), null).leaf(false);
        return builder.build();
    }

    // The centre sections of a wider doorway retract towards the nearer hinge.
    // Resolve the run only once at the start of the animation, on the client thread.
    static int distance(net.minecraft.client.multiplayer.ClientLevel world, BlockPos pos, BlockState state) {
        var left = state.getValue(FACING).getClockWise();
        var probe = new BlockPos.MutableBlockPos();
        for (int d = 1; d <= DoorAnimations.RANGE; d++) {
            probe.set(pos).move(left, d);
            if (!world.hasChunkAt(probe) || !samePanel(state, world.getBlockState(probe))) return d - 1;
            probe.set(pos).move(left.getOpposite(), d);
            if (!world.hasChunkAt(probe) || !samePanel(state, world.getBlockState(probe))) return 1 - d;
        }
        return DoorAnimations.RANGE;
    }

    // Read the jamb once at the start of the swing. An air-backed centre
    // section must retract about the same spring line as the section above.
    static int retractRows(BlockGetter world, BlockPos hinge, BlockState state, int mask) {
        if (!PanelDoorBlock.fitted(state) || PanelDoorBlock.mount(state) != PanelDoorBlock.Mount.ARCH) return 0;
        var front = state.getValue(FACING);
        var cell = ArchCrown.at(world, hinge.relative(front.getOpposite()), front, mask);
        return cell == null ? 0 : Math.max(0, cell.rows() - cell.row());
    }

    static void pose(PoseStack stack, BlockState state, int mask, float progress, int distance, int rim, int depth,
                     int retractRows) {
        var front = state.getValue(FACING);
        boolean left = (mask & LEFT) != 0 || distance > 0;
        double along = (left ? 1 : -1) * ((32 - rim) / 64.0 + Math.abs(distance));
        double out = (36 - depth) / 64.0;
        double x = .5 + front.getStepX() * out - front.getStepZ() * along;
        double z = .5 + front.getStepZ() * out + front.getStepX() * along;
        stack.translate(x, 0, z);
        stack.mulPose(Axis.YP.rotationDegrees((left ? -90 : 90) * progress));
        if (distance != 0) {
            // Stow the infill just behind the outer leaf, keeping its grain attached.
            float span = 1 - .999f * progress;
            // Retract below the carved board faces before they overlap.
            float thickness = PanelDoorBlock.fitted(state) && PanelDoorBlock.mount(state) == PanelDoorBlock.Mount.ARCH
                    ? .23f + .77f * (float)Math.pow(1-progress, 5) : 1 - .65f * progress;
            boolean ns = front.getAxis() == Direction.Axis.Z;
            // Shrink into the centre of the timber so the two faces never
            // occupy the same plane as the outer leaf during the swing.
            float inset = (1 - thickness) * 4 / 64f;
            // The point of an arched infill is taller than the outer leaf.
            // Fold the crown into the same envelope, leaving the foot fixed.
            float shift = retractRows > 0 ? (1 - retractRows) * (1 - span) : 0;
            stack.translate(-front.getStepX() * inset, shift, -front.getStepZ() * inset);
            stack.scale(ns ? span : thickness, retractRows > 0 ? span : 1, ns ? thickness : span);
        }
        stack.translate(-x, 0, -z);
    }

    private final class Draw {
        final BlockState state;
        final BlockPos pos;
        final int mask, rotation;
        final QuadEmitter out;
        final SodiumTerrain.Quads quads;
        final Direction front;
        final float nx, nz, depth, x0, width, height, jamb, edge;
        final boolean left, flush, fitted;
        final DoorCrown crown;
        boolean open, verticalTrim, capped;

        Draw(BlockGetter world, BlockState state, BlockPos pos, int mask, int rim, int seat,
             QuadEmitter out, SodiumTerrain.Quads quads) {
            this.state = state;
            this.pos = pos == null ? BlockPos.ZERO : pos;
            this.mask = mask;
            this.out = out;
            this.quads = quads;
            front = state.getValue(FACING);
            rotation = front.get2DDataValue();
            nx = front.getStepX();
            nz = front.getStepZ();
            depth = seat / 64f;
            flush = PanelDoorBlock.mount(state) == PanelDoorBlock.Mount.ARCH;
            fitted = flush && PanelDoorBlock.fitted(state);
            crown = DoorCrown.at(world, pos, front, seat, fitted, mask, style);
            left = (mask & LEFT) != 0;
            jamb = rim / 64f;
            edge = PanelDoorBlock.leafEdge(seat, mask, rim) / 64f;
            float meeting = (fitted ? .015f : .15f) / 64f;
            x0 = left ? edge : meeting;
            width = 1 - x0 - ((mask & RIGHT) != 0 ? edge : meeting);
            height = !fitted && (mask & TOP) != 0 ? 60/64f : 1;
        }

        void trim(String name) {
            verticalTrim = !name.equals("lintel");
            fittings.group(name)[rotation].forEach(q -> face(q, false, verticalTrim));
        }

        void leaf(boolean open) {
            if (fitted && crown != null && crown.solid()) return;
            this.open = open;
            var part = state.getValue(PanellingBlock.PART);
            String prefix = (fitted ? "fitted/" : "") + style + "/" + (part == PanellingBlock.Part.DADO ? "bottom" : part.getSerializedName()) + "/";
            fittings.group(prefix + "uprights")[rotation].forEach(q -> face(q, true, true));
            fittings.group(prefix + "rails")[rotation].forEach(q -> face(q, true, false));
            if ((mask & BOTTOM) != 0 && (mask & (LEFT | RIGHT)) != 0) {
                fittings.group(style + (left ? "/left" : "/right"))[rotation].forEach(q -> face(q, true, false));
            }
        }

        void face(QuadView q, boolean leaf, boolean upright) {
            if (crown == null) out.copyFrom(q).nominalFace(null);
            // The atlas phase and UVs are chosen before turning the finished board.
            boolean brass = q.tag() == FurnitureMeshes.BRASS;
            if (leaf && crown != null && !capped && q.tag() == FurnitureMeshes.WOOD) {
                capped = true;
                cap(q);
                if (fitted) crown.moulding(x0, x0 + width, (count, band) ->
                        rail(q, count, band));
            }
            Direction face = q.lightFace();
            int tile = Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), face);
            // Turn both the UVs and the six-by-six tile grid so the grain
            // continues up the stile across a vertical block boundary.
            boolean vertical = upright && q.tag() == FurnitureMeshes.WOOD && face.getAxis() != Direction.Axis.Y;
            if (vertical) tile = (5 - tile % 6) * 6 + tile / 6;
            var sprite = brass ? fittings.brass : (q.tag() == FurnitureMeshes.INLAY ? inlay : wood)[tile];
            for (int i = 0; i < 4; i++) {
                float x = q.x(i) - .5f, z = q.z(i) - .5f;
                float along = .5f + x * nz - z * nx;
                float inward = 4/64f - x * nx - z * nz;
                // Keep the fixed bead behind the stone when the timber is flush.
                if (flush && !leaf) inward += (!fitted && edge == jamb ? 1.25f : 4.25f)/64f;
                // Keep hardware at its forged size and a constant setback from the meeting edge.
                if (brass) along += left ? x0 + width - 1 : x0;
                else if (leaf) along = x0 + along * width;
                else if (verticalTrim) along += (along < .5f ? 1 : -1) * (edge - 4/64f);
                float y = q.y(i);
                if (brass && (mask & TOP) != 0) y -= 21/64f; // Low door, centre grip on its own lock rail.
                else if (leaf && !brass) y *= height;
                if (leaf && crown != null) y = crown.leafHeight(y, brass);
                if (crown == null) {
                    if (vertical) out.uv(i, q.v(i), 16 - q.u(i));
                    vertex(i, along, y, inward);
                } else {
                    var p = crown.points[i];
                    p[0] = along;
                    p[1] = y;
                    p[2] = inward;
                    p[3] = vertical ? q.v(i) : q.u(i);
                    p[4] = vertical ? 16 - q.u(i) : q.v(i);
                }
            }
            if (crown == null) {
                finish(sprite, brass);
                return;
            }
            // The intersection is convex. Emit adjacent pairs of triangles as
            // one quad, duplicating only the last corner of an odd triangle.
            int count = crown.clip(leaf && !brass);
            for (int start = 1; start + 1 < count; start += 2) {
                out.copyFrom(q).nominalFace(null);
                for (int i = 0; i < 4; i++) {
                    var p = crown.points[i == 0 ? 0 : Math.min(count - 1, start + i - 1)];
                    vertex(i, p[0], p[1], p[2]);
                    out.uv(i, p[3], p[4]);
                }
                if (out.faceNormal().lengthSquared() > .5f) finish(sprite, brass);
            }
        }

        // Close the cut across the thickness of the timber. These are exposed
        // when the leaf swings out, even though the arch hides them when shut.
        private void cap(QuadView board) {
            for (int i = 0; i < 4; i++) {
                crown.points[i][0] = i < 2 ? x0 : x0 + width;
                crown.points[i][1] = i == 1 || i == 2 ? height : 0;
            }
            int count = crown.clip(false);
            var sprite = wood[Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), Direction.UP)];
            for (int i = 0; i < count; i++) {
                var a = crown.points[i];
                var b = crown.points[(i+1) % count];
                if (a[0] == b[0] && (a[0] == x0 || a[0] == x0 + width)) continue;
                if (a[1] == b[1] && (a[1] == 0 || a[1] == height && (!fitted || (mask & TOP) == 0))) continue;
                out.copyFrom(board).nominalFace(null);
                for (int k = 0; k < 4; k++) {
                    var p = k == 0 || k == 3 ? a : b;
                    // Match the 1/1024-block relief on each timber face.
                    float inward = (k < 2 ? .0625f : 7.9375f)/64f;
                    vertex(k, p[0], p[1], inward);
                    out.uv(k, 16 * (Math.abs(a[0]-b[0]) > Math.abs(a[1]-b[1]) ? p[0] : p[1]), 16 * inward);
                }
                if (out.faceNormal().lengthSquared() > .5f) finish(sprite, false);
            }
        }

        private void rail(QuadView board, int count, boolean band) {
            for (int side = 0; side < 2; side++) {
                var face = side == 0 ? front : front.getOpposite();
                var tile = Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), face);
                var sprite = (band ? inlay : wood)[tile];
                for (int start = 1; start + 1 < count; start += 2) {
                    out.copyFrom(board).nominalFace(null).tag(band ? FurnitureMeshes.INLAY : FurnitureMeshes.WOOD);
                    for (int i = 0; i < 4; i++) {
                        int index = i == 0 ? 0 : Math.min(count-1, start+i-1);
                        var p = crown.points[side == 0 ? count-1-index : index];
                        vertex(i, p[0], p[1], side == 0 ? p[2] : 8/64f-p[2]);
                        out.uv(i, (side == 0 ? p[0] : 1-p[0])*16, (1-p[1])*16);
                    }
                    if (out.faceNormal().lengthSquared() > .5f) finish(sprite, false);
                }
            }
        }

        private void vertex(int i, float along, float y, float inward) {
            if (open) {
                float reach = left ? along - jamb : 1 - jamb - along;
                along = left ? jamb + inward : 1 - jamb - inward;
                inward = -reach;
            }
            float forward = .5f - depth + 4/64f - inward;
            out.pos(i, .5f + nx * forward + nz * (along - .5f), y,
                    .5f + nz * forward - nx * (along - .5f));
        }

        private void finish(TextureAtlasSprite sprite, boolean brass) {
            FurnitureMeshes.finishFace(out, false);
            if (!brass) out.spriteBake(sprite, 0);
            if (quads == null) out.emit();
            else quads.add(out, sprite);
        }
    }
}

package com.oliver.oikos.client;

import com.oliver.oikos.BookshelfDoorBlock;
import com.oliver.oikos.DoorSwing;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import static com.oliver.oikos.BookshelfDoorBlock.*;

/** Reuse the closed leaf's polished case and single, deeper book bank.
 * The complete assembly moves together, including when opened from behind. */
final class DoorLeaves {
    private static final float RIM = 3 / 64f;
    private final Casework casework;
    private final Rows rows;

    // A book row has no join-dependent cull faces or wood tiles. Transform
    // each pose once per atlas and share it between both timbers. No world
    // or position enters the key. Unused rows and poses cost nothing.
    static final class Rows {
        private record Pose(Mesh row, DoorSwing size, Direction opening, boolean left, boolean reversed) {}
        private final ConcurrentHashMap<Pose, Mesh> poses = new ConcurrentHashMap<>();
        private final Renderer renderer;

        Rows(Renderer renderer) {
            this.renderer = renderer;
        }

        Mesh posed(Mesh row, DoorSwing size, Direction opening, boolean left, boolean reversed) {
            return poses.computeIfAbsent(new Pose(row, size, opening, left, reversed), this::bake);
        }

        private Mesh bake(Pose pose) {
            var builder = renderer.meshBuilder();
            var transform = new Hinge(builder.getEmitter(), pose.size, pose.opening, pose.left, 0, true, pose.reversed);
            pose.row.forEach(transform);
            return builder.build();
        }
    }
    private final BookshelfModel.Bank books;

    record Casework(BookshelfModel.Panels[] narrow, BookshelfModel.Panels[] wide, Mesh leftPull, Mesh rightPull) {
        static Casework bake(BakedModel door, Renderer renderer, TextureAtlasSprite[] tiles, Mesh pull) {
            return new Casework(
                    BookshelfModel.bakeCabinet(door, renderer, tiles, false, DoorSwing.NARROW),
                    BookshelfModel.bakeCabinet(door, renderer, tiles, false, DoorSwing.WIDE),
                    mount(renderer, pull, false), mount(renderer, pull, true));
        }
    }

    DoorLeaves(BakedModel door, Renderer renderer, TextureAtlasSprite[] tiles,
               BookshelfModel.Bank books, BakedModel handle) {
        this(Casework.bake(door, renderer, tiles, BookshelfModel.bakePull(handle, renderer)), books, new Rows(renderer));
    }

    DoorLeaves(Casework casework, BookshelfModel.Bank books, Rows rows) {
        this.rows = rows;
        this.casework = casework;
        this.books = books;
    }

    // Bake the recessed grip on the free stile. A half turn exchanges both
    // faces for a right-hinged leaf without reversing the winding of the quads.
    private static Mesh mount(Renderer renderer, Mesh pull, boolean rightHinge) {
        var builder = renderer.meshBuilder();
        var out = builder.getEmitter();
        pull.forEach(q -> {
            out.copyFrom(q).nominalFace(null);
            for (int i = 0; i < 4; i++) {
                float x = rightHinge ? (float) DoorSwing.WIDE.width - q.x(i) : q.x(i);
                float z = rightHinge ? 1 - q.z(i) : q.z(i);
                out.pos(i, x, q.y(i), z * (float) DoorSwing.DEPTH);
            }
            out.emit();
        });
        return builder.build();
    }

    private static int jambs(BlockState state, int mask) {
        return (state.getValue(SWING_BACK) ? reversed(mask) : mask) & (LEFT | RIGHT);
    }

    // The cached mesh is in the final pose. Undo its rotation around the
    // same physical jamb as the collision geometry, including reversed cells.
    static void pose(PoseStack matrices, BlockState open, int mask, float progress) {
        int sides = jambs(open, mask);
        if (sides == 0 || progress >= 1) return;
        Direction front = BookshelfDoorBlock.openingSide(open);
        int sign = (sides & LEFT) != 0 ? 1 : -1;
        var size = sides == (LEFT | RIGHT) ? DoorSwing.NARROW : DoorSwing.WIDE;
        float nx = front.getStepX(), nz = front.getStepZ();
        float x = .5f + .5f * nx + sign * nz * (RIM - .5f);
        float z = .5f + .5f * nz - sign * nx * (RIM - .5f);
        float remaining = 1 - progress;
        // A closed shelf is flush to the front of the block. The hinge
        // advances by one leaf thickness as the quarter-depth case swings.
        double recess = DoorSwing.DEPTH * remaining;
        matrices.translate(x - nx * recess, 0, z - nz * recess);
        matrices.mulPose(Axis.YP.rotation(sign * remaining * (float) Math.acos(size.cos)));
        matrices.translate(-x, 0, -z);
    }

    void emit(QuadEmitter out, BlockState state, BlockPos pos, int mask) {
        int sides = jambs(state, mask);
        if (sides == 0) return;
        Direction opening = BookshelfDoorBlock.openingSide(state);
        boolean reversed = state.getValue(SWING_BACK);
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        var pair = Synapheia.books(x, y, z);
        int phase = Synapheia.rowPhase(x, y, z);
        var size = sides == (LEFT | RIGHT) ? DoorSwing.NARROW : DoorSwing.WIDE;
        // Both jambs in this cell mean one complete door, hinged on the fixed front's left.
        leaf(out, pos, opening, mask, size, (sides & LEFT) != 0, pair, phase, reversed);
    }

    private void leaf(QuadEmitter out, BlockPos pos, Direction opening, int mask, DoorSwing size,
                      boolean left, Synapheia.BookPair pair, int phase, boolean reversed) {
        var transform = new Hinge(out, size, opening, left, mask, false, reversed);
        Direction fixed = reversed ? opening.getOpposite() : opening;
        int joins = ~mask & (TOP | BOTTOM);
        for (var panels : size == DoorSwing.NARROW ? casework.narrow : casework.wide) {
            Direction face = switch (panels.face()) {
                case NORTH -> fixed;
                case SOUTH -> fixed.getOpposite();
                case EAST -> fixed.getClockWise();
                case WEST -> fixed.getCounterClockWise();
                default -> panels.face();
            };
            int tile = Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), face);
            for (var part : panels.parts()) part.heights()[joins >> 2][tile].forEach(transform);
        }
        boolean lower = (joins & BOTTOM) != 0;
        if (!lower) {
            // The paired pulls always sit on the free stile, independent of
            // which face was chosen for the swing.
            var grip = reversed ? new Hinge(out, size, opening, left, mask, false, false) : transform;
            (left ? casework.leftPull : casework.rightPull).forEach(grip);
        }
        int index = pair.front();
        Mesh upper = books.books()[index].upper();
        Mesh base = books.books()[Synapheia.lowerRow(index, phase)].bottom(lower);
        rows.posed(upper, size, opening, left, reversed).outputTo(out);
        rows.posed(base, size, opening, left, reversed).outputTo(out);
    }

    /** Rigid rotation of the finished leaf. No per-vertex allocation or atlas lookup. */
    private static final class Hinge implements Consumer<QuadView> {
        private final QuadEmitter out;
        private final int mask;
        private final float ox, oz, xx, xz, zx, zz, bookScale;
        private final boolean books;

        Hinge(QuadEmitter out, DoorSwing size, Direction opening, boolean left, int mask, boolean books, boolean reversed) {
            this.books = books;
            this.out = out;
            this.mask = mask;
            float dir = left ? -1 : 1;
            float nx = opening.getStepX(), nz = opening.getStepZ();
            float ix = -nz * dir, iz = nx * dir;
            float cos = (float) size.cos, sin = (float) size.sin;
            float width = (float) size.width, depth = (float) DoorSwing.DEPTH;
            // Flat X points from screen right to left, flat Z from front to back.
            // Opening from the passage rotates the flat assembly by a half
            // turn *before* the hinge rotation. Reversing both axes preserves
            // winding, keeps the same books and projects the same grain.
            float sign = reversed ? -1 : 1;
            xx = sign * dir * (ix * cos + nx * sin);
            xz = sign * dir * (iz * cos + nz * sin);
            zx = sign * (ix * sin - nx * cos);
            zz = sign * (iz * sin - nz * cos);
            float edge = left != reversed ? width : 0;
            // At 90 degrees the cap lies exactly on the wall plane. It faces
            // into the jamb, opposite the outward faces of the frame.
            float rear = reversed ? 0 : depth;
            ox = .5f + nx * .5f + ix * (RIM - .5f) - zx * rear - xx * edge;
            oz = .5f + nz * .5f + iz * (RIM - .5f) - zz * rear - xz * edge;
            bookScale = (width - 2 * RIM) / (1 - 2 * RIM);
        }

        @Override
        public void accept(QuadView q) {
            if (!books && ((q.cullFace() == Direction.UP && (mask & TOP) == 0)
                    || (q.cullFace() == Direction.DOWN && (mask & BOTTOM) == 0))) return;
            out.copyFrom(q).cullFace(null).nominalFace(null);
            Direction normal = q.lightFace();
            float ax = normal.getStepX(), az = normal.getStepZ();
            for (int i = 0; i < 4; i++) {
                float x = q.x(i), z = q.z(i);
                if (books) x = RIM + (x - RIM) * bookScale;
                out.pos(i, ox + xx * x + zx * z, q.y(i), oz + xz * x + zz * z);
                out.normal(i, xx * ax + zx * az, normal.getStepY(), xz * ax + zz * az);
            }
            out.emit();
        }
    }
}

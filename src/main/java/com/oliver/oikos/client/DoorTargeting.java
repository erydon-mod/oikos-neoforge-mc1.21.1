package com.oliver.oikos.client;

import com.oliver.oikos.ArchDoorFit;
import com.oliver.oikos.JoineryBlock;
import com.oliver.oikos.CofferedCeilingBlock;
import com.oliver.oikos.ChairBlock;
import com.oliver.oikos.CorniceBlock;
import com.oliver.oikos.MirrorBlock;
import com.oliver.oikos.LightFixture;
import com.oliver.oikos.PanellingBlock;
import com.oliver.oikos.PanelDoorBlock;
import com.oliver.oikos.RailingBlock;
import com.oliver.oikos.PictureLightBlock;
import com.oliver.oikos.ShallowStairsBlock;
import com.oliver.oikos.SinkProjection;
import com.oliver.oikos.SofaBlock;
import com.oliver.oikos.SpotlightMount;
import com.oliver.oikos.SpiralStairBlock;
import com.oliver.oikos.SwitchBlock;
import com.oliver.oikos.WineRackBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.BlockGetter;
import org.jetbrains.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.List;

import static com.oliver.oikos.BookshelfDoorBlock.*;

/** Vanilla only tests the shapes of blocks the ray enters. A swung shelf can
 * reach two adjacent cells, and lamps project into panels or overhang their cell. */
public final class DoorTargeting {
    // Four facings × sixteen door frame masks, plus overhanging lamps.
    // Reuse their decompositions on the client thread, with no world references.
    private static final IdentityHashMap<VoxelShape, List<AABB>> OPEN_BOXES = new IdentityHashMap<>(96);
    private final BlockGetter world;
    private final Vec3 eye;
    private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
    private final CollisionContext obstructionContext;
    private BlockHitResult nearest;

    // Each DDA step moves one cell along one axis. Within the same Y layer,
    // remember which positions of the previous 3×3 window held no projecting shape.
    // One padding bit per row keeps horizontal shifts from wrapping.
    private static final int WINDOW = 0x777, CENTER = 0x020;
    private int previousY, previousOffset, clear, empty, checkedAbove, checkedBelow;

    private DoorTargeting(BlockGetter world, Vec3 eye, BlockHitResult vanilla, Entity camera) {
        this.world = world;
        this.eye = eye;
        nearest = vanilla;
        // From the passage, vanilla can reach the owner first and return an
        // outlying leaf before testing a solid block between it and the eye.
        obstructionContext = projectedOwner(world, vanilla) != null
                ? (camera == null ? CollisionContext.empty() : CollisionContext.of(camera)) : null;
    }

    public static BlockHitResult pick(BlockGetter world, Vec3 eye, BlockHitResult vanilla, Entity camera) {
        return pick(world, eye, vanilla, camera, Double.POSITIVE_INFINITY);
    }

    public static BlockHitResult pick(BlockGetter world, Vec3 eye, BlockHitResult vanilla, Entity camera, double reach) {
        var ray = new DoorTargeting(world, eye, vanilla, camera);
        var hit = BlockGetter.traverseBlocks(eye, vanilla.getLocation(), ray, DoorTargeting::visit, r -> r.nearest);
        // A panel's rectangular outline can stop the ray at the cornice
        // plane, before a switch recessed in the field. Test only the plate
        // on the struck face, within the original reach.
        var side = hit.getDirection();
        if (hit.getType() != HitResult.Type.BLOCK) return hit;
        // A multiface layer may include a selection post below the actual
        // veneer. Aim through that helper only when a light is mounted there.
        var wall = world.getBlockState(hit.getBlockPos());
        if (eye.y < hit.getLocation().y && SpotlightMount.helper(wall)) {
            var pos = hit.getBlockPos().below();
            var lamp = world.getBlockState(pos);
            if (lamp.getBlock() instanceof PictureLightBlock light && light.fixture().spotlight()) {
                var delta = hit.getLocation().subtract(eye);
                var end = eye.add(delta.normalize().scale(Math.min(reach, delta.length() + 1)));
                var disc = lamp.getShape(world, pos).clip(eye, end, pos);
                if (disc != null) return disc;
            }
        }
        if (!side.getAxis().isHorizontal()) return hit;
        // ERYDON gives an empty arch section a full selection cube. From the
        // far side, reach only the fitted leaf in that same empty passage.
        if (!(wall.getBlock() instanceof JoineryBlock) && ArchDoorFit.aligned(wall, side)
                && wall.getCollisionShape(world, hit.getBlockPos()).isEmpty()) {
            var at = hit.getBlockPos().relative(side.getOpposite());
            var door = world.getBlockState(at);
            if (door.getBlock() instanceof PanelDoorBlock && PanelDoorBlock.fitted(door)
                    && door.getValue(FACING) == side.getOpposite()) {
                var delta = hit.getLocation().subtract(eye);
                var end = eye.add(delta.normalize().scale(Math.min(reach, delta.length() + 1.125)));
                var leaf = door.getShape(world, at).clip(eye, end, at);
                if (leaf != null) return leaf;
            }
        }
        if (PanellingBlock.panelFace(wall, side) == null) return hit;
        var owner = hit.getBlockPos().relative(side);
        var state = world.getBlockState(owner);
        if (!(state.getBlock() instanceof SwitchBlock) || state.getValue(SwitchBlock.FACING) != side) return hit;
        var delta = hit.getLocation().subtract(eye);
        var end = eye.add(delta.normalize().scale(Math.min(reach, delta.length() + 1)));
        var plate = state.getShape(world, owner).clip(eye, end, owner);
        return plate == null ? hit : plate;
    }

    private BlockHitResult visit(BlockPos cell) {
        if (obstructionContext != null && !cell.equals(nearest.getBlockPos())) {
            var state = world.getBlockState(cell);
            if (!state.isAir()) test(cell, state.getShape(world, cell, obstructionContext));
        }
        // A lamp on low layers can lie wholly below the cell that owns it.
        // The lower half of a shallow stair also projects into this cell.
        probe.setWithOffset(cell, Direction.UP);
        var above = world.getBlockState(probe);
        if (above.getBlock() instanceof RailingBlock
                || (above.getBlock() instanceof PictureLightBlock lamp && lamp.deskMounted())
                || (above.getBlock() instanceof ShallowStairsBlock stair && !stair.upper())) {
            test(probe, above.getShape(world, probe));
        }
        int offset = 4 * cell.getX() + cell.getZ();
        int shift = offset - previousOffset;
        boolean sameLevel = cell.getY() == previousY;
        // A light can lie almost a full block above its owner. Reuse the
        // previous ring's air checks so we only probe below solid candidates.
        empty = sameLevel ? Integer.rotateRight(empty, shift) & WINDOW : 0;
        if ((empty & CENTER) == 0) {
            var support = world.getBlockState(cell);
            if (support.isAir()) empty |= CENTER;
            else testBelow(cell, support);
        }
        // An exposed back can be hit through empty air above its seat.
        if ((empty & CENTER) != 0 && RailingSections.sofaBelow(world, cell)) testBelow(cell, null);
        checkedAbove = sameLevel ? Integer.rotateRight(checkedAbove, shift) & WINDOW : 0;
        checkedBelow = sameLevel ? Integer.rotateRight(checkedBelow, shift) & WINDOW : 0;
        if (RailingSections.near(world, cell)) {
            // Stairs can rise into the next row. Obliques laid on lower slabs
            // can overhang the neighbouring cell in both X/Z and Y.
            // The top tread of a spiral can project just above a diagonal cell.
            for (int bits = WINDOW & ~checkedBelow; bits != 0; bits &= bits-1) {
                int k = Integer.numberOfTrailingZeros(bits);
                probe.set(cell.getX() + (k>>2) - 1, cell.getY()-1, cell.getZ() + (k&3) - 1);
                var lower = world.getBlockState(probe);
                if (lower.getBlock() instanceof SpiralStairBlock || lower.getBlock() instanceof RailingBlock
                        || SinkProjection.above(lower) || PictureLightBlock.grand(lower)) {
                    test(probe, lower.getShape(world, probe));
                }
            }
            checkedBelow = WINDOW;
            for (int bits = WINDOW & ~CENTER & ~checkedAbove; bits != 0; bits &= bits-1) {
                int k = Integer.numberOfTrailingZeros(bits);
                probe.set(cell.getX() + (k>>2) - 1, cell.getY()+1, cell.getZ() + (k&3) - 1);
                var upper = world.getBlockState(probe);
                if (upper.getBlock() instanceof RailingBlock || PictureLightBlock.grand(upper)) {
                    test(probe, upper.getShape(world, probe));
                }
            }
            checkedAbove = WINDOW;
        }
        clear = sameLevel ? Integer.rotateRight(clear, shift) & WINDOW : 0;
        previousY = cell.getY();
        previousOffset = offset;
        int candidates = WINDOW & ~CENTER & ~clear & ~empty;
        for (; candidates != 0; candidates &= candidates - 1) {
            int slot = Integer.numberOfTrailingZeros(candidates);
            int dx = (slot >> 2) - 1, dz = (slot & 3) - 1;
            probe.set(cell.getX() + dx, cell.getY(), cell.getZ() + dz);
            var state = world.getBlockState(probe);
            if (state.isAir()) {
                empty |= 1 << slot;
                continue;
            }
            var light = state.getBlock() instanceof PictureLightBlock lamp ? lamp : null;
            boolean plate = state.getBlock() instanceof SwitchBlock || state.getBlock() instanceof MirrorBlock;
            if (state.getBlock() instanceof CorniceBlock || state.getBlock() instanceof ChairBlock
                    || state.getBlock() instanceof RailingBlock || state.getBlock() instanceof SpiralStairBlock
                    || SinkProjection.sideways(state)) {
                // These tests cover the whole remaining ray, even if a
                // diagonal runs on into the next cell.
                clear |= 1 << slot;
                if (nearest.getType() != HitResult.Type.BLOCK || !probe.equals(nearest.getBlockPos())) {
                    test(probe, state.getShape(world, probe));
                }
                continue;
            }
            // Only the rear pair of glazed leaves crosses a block boundary.
            if (state.getBlock() instanceof WineRackBlock && state.getValue(WineRackBlock.OPEN)) {
                var face = state.getValue(FACING);
                if (dx == face.getStepX() && dz == face.getStepZ()) test(probe, state.getShape(world, probe));
                continue;
            }
            if (state.getBlock() instanceof PanelDoorBlock && PanelDoorBlock.mount(state).recessed()) {
                var face = state.getValue(FACING);
                if (dx == face.getStepX() && dz == face.getStepZ()) testCached(probe, state.getShape(world, probe));
                continue;
            }
            if (!plate && light == null && !isOpen(state)) {
                clear |= 1 << slot;
                continue;
            }
            if (nearest.getType() == HitResult.Type.BLOCK && probe.equals(nearest.getBlockPos())) continue;
            if (plate) {
                var facing = state.getValue(SwitchBlock.FACING);
                if (dx == facing.getStepX() && dz == facing.getStepZ()) test(probe, state.getShape(world, probe));
                continue;
            }
            if (light != null) {
                if (light.projects(state, dx, dz)) {
                    var shape = state.getShape(world, probe);
                    if (light.wallMounted()) test(probe, shape);
                    else testCached(probe, shape);
                }
                continue;
            }
            // An open door can face a later cell, so keep checking its direction.
            var front = openingSide(state);
            if (dx * front.getStepX() + dz * front.getStepZ() != -1) continue;
            testCached(probe, state.getShape(world, probe));
        }
        // A neighbouring shape can extend into a later cell. Keep checking
        // for a nearer hit until the ray reaches the selected surface.
        var p = nearest.getLocation();
        return Mth.floor(p.x) == cell.getX() && Mth.floor(p.y) == cell.getY()
                && Mth.floor(p.z) == cell.getZ() ? nearest : null;
    }

    private void testBelow(BlockPos cell, @Nullable BlockState support) {
        probe.setWithOffset(cell, Direction.DOWN);
        var below = world.getBlockState(probe);
        if (below.getBlock() instanceof SofaBlock) {
            test(probe, below.getShape(world, probe));
        } else if (support != null && below.getBlock() instanceof PictureLightBlock light
                && light.fixture().mount == LightFixture.Mount.CEILING
                && (light.fixture().spotlight() || support.getBlock() instanceof CofferedCeilingBlock)) {
            testCached(probe, below.getShape(world, probe));
        }
    }

    private void test(BlockPos owner, VoxelShape shape) {
        var hit = shape.clip(eye, nearest.getLocation(), owner.immutable());
        if (hit != null) nearest = hit;
    }

    private void testCached(BlockPos owner, VoxelShape shape) {
        if (shape.isEmpty()) return;
        var boxes = OPEN_BOXES.get(shape);
        if (boxes == null) {
            // Other mods may supply dynamic shapes. Never grow this cache for them.
            if (OPEN_BOXES.size() >= 96) {
                test(owner, shape);
                return;
            }
            OPEN_BOXES.put(shape, boxes = shape.toAabbs());
        }
        var end = nearest.getLocation();
        var delta = end.subtract(eye);
        if (delta.lengthSqr() < 1e-7) return;
        // Preserve vanilla's special case for rays starting inside the leaf.
        var start = eye.add(delta.scale(.001));
        for (var box : boxes) {
            if (box.contains(start.x - owner.getX(), start.y - owner.getY(), start.z - owner.getZ())) {
                nearest = new BlockHitResult(start, Direction.getNearest(delta.x, delta.y, delta.z).getOpposite(),
                        owner.immutable(), true);
                return;
            }
        }
        var hit = AABB.clip(boxes, eye, end, owner.immutable());
        if (hit != null) nearest = hit;
    }

    @Nullable
    private static BlockState projectedOwner(BlockGetter world, BlockHitResult hit) {
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        var owner = hit.getBlockPos();
        var p = hit.getLocation();
        if (p.y >= owner.getY() - .0000001 && p.y <= owner.getY() + 1.0000001
                && Math.abs(p.x - owner.getX() - .5) <= .5000001
                && Math.abs(p.z - owner.getZ() - .5) <= .5000001) {
            return null;
        }
        var state = world.getBlockState(owner);
        return isOpen(state) || state.getBlock() instanceof RailingBlock || state.getBlock() instanceof PanelDoorBlock || state.getBlock() instanceof CorniceBlock || state.getBlock() instanceof ChairBlock
                || state.getBlock() instanceof MirrorBlock || state.getBlock() instanceof PictureLightBlock
                || state.getBlock() instanceof SpiralStairBlock || state.getBlock() instanceof SofaBlock || SinkProjection.sink(state)
                || state.getBlock() instanceof SwitchBlock || state.getBlock() instanceof WineRackBlock
                ? state : null;
    }

    /** Keep interaction packets within one block of the owner centre
     * on any axis. Keep the real surface for aiming and entity occlusion,
     * then use the hinge or unrecessed fitting for predicted use and its packet. */
    public static BlockHitResult interactionHit(BlockGetter world, BlockHitResult hit) {
        var state = projectedOwner(world, hit);
        // Even the tips of the rack's rear leaves stay within one block of its centre.
        if (state == null || state.getBlock() instanceof WineRackBlock) return hit;
        var pos = hit.getBlockPos();
        if (state.getBlock() instanceof RailingBlock || state.getBlock() instanceof SpiralStairBlock
                || state.getBlock() instanceof SofaBlock || SinkProjection.sink(state)) {
            var p = hit.getLocation();
            return new BlockHitResult(new Vec3(Mth.clamp(p.x, pos.getX(), pos.getX()+1.0),
                    Mth.clamp(p.y, pos.getY(), pos.getY()+1.0), Mth.clamp(p.z, pos.getZ(), pos.getZ()+1.0)),
                    hit.getDirection(), pos, hit.isInside());
        }
        if (state.getBlock() instanceof PanelDoorBlock || state.getBlock() instanceof CorniceBlock || state.getBlock() instanceof ChairBlock) {
            var p = hit.getLocation();
            return new BlockHitResult(new Vec3(Mth.clamp(p.x, pos.getX(), pos.getX()+1.0), p.y,
                    Mth.clamp(p.z, pos.getZ(), pos.getZ()+1.0)), hit.getDirection(), pos, hit.isInside());
        }
        if (state.getBlock() instanceof PictureLightBlock lamp && lamp.fixture().mount == LightFixture.Mount.CEILING
                && !lamp.fixture().spotlight() && hit.getLocation().y > pos.getY() + 1) {
            // A rose or flush light can now lie almost a block above its owner.
            hit = new BlockHitResult(hit.getLocation().with(Direction.Axis.Y, pos.getY() + 1),
                    hit.getDirection(), pos, hit.isInside());
        }
        if (state.getBlock() instanceof PictureLightBlock lamp && lamp.fixture() == LightFixture.GOTHIC_PENDANT) {
            var p = hit.getLocation();
            var centre = Vec3.atCenterOf(pos);
            if (Math.abs(p.x - centre.x) < 1 && Math.abs(p.z - centre.z) < 1) return hit;
            // The outermost drip trays of the large wheel are beyond packet reach.
            return new BlockHitResult(new Vec3(Mth.clamp(p.x, centre.x - .99, centre.x + .99), p.y,
                    Mth.clamp(p.z, centre.z - .99, centre.z + .99)), hit.getDirection(), pos, hit.isInside());
        }
        if (state.getBlock() instanceof PictureLightBlock lamp && lamp.fixture().spotlight()) {
            var surface = hit.getLocation().subtract(0, SpotlightMount.rise(world, pos), 0);
            return new BlockHitResult(surface, hit.getDirection(), pos, hit.isInside());
        }
        if (state.getBlock() instanceof PictureLightBlock lamp && lamp.deskMounted()) {
            var surface = hit.getLocation().add(0, PictureLightBlock.deskDrop64(world, pos) / 64.0, 0);
            return new BlockHitResult(surface, hit.getDirection(), pos, hit.isInside());
        }
        if (!isOpen(state)) {
            double inset = state.getBlock() instanceof MirrorBlock
                    ? PanellingBlock.insetEighths(world, pos, state.getValue(MirrorBlock.FACING)) / 8.0
                    : PictureLightBlock.inset(world, pos, state);
            if (inset == 0) return hit;
            var surface = hit.getLocation().relative(state.getValue(PictureLightBlock.FACING), inset);
            return new BlockHitResult(surface, hit.getDirection(), pos, hit.isInside());
        }
        var front = openingSide(state);
        int mask = frameMask(state, world, pos);
        if (state.getValue(SWING_BACK)) mask = reversed(mask);
        var jamb = (mask & LEFT) != 0 ? front.getClockWise() : front.getCounterClockWise();
        var hinge = Vec3.atCenterOf(pos).relative(front, .5).relative(jamb, .5 - 1.5 / 64)
                .with(Direction.Axis.Y, hit.getLocation().y);
        return new BlockHitResult(hinge, hit.getDirection(), pos, hit.isInside());
    }
}

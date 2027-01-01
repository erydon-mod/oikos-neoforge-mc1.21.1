package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;

import static com.oliver.oikos.RailingBlock.*;

/** Local route rules shared by picking, rendering and spacing edits. No lookup
 * extends beyond the two-block border supplied by chunk meshers. */
final class RailingConnections {
    private final BlockGetter view;
    private final BookshelfDoorBlock.PanelAccess access;
    private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
    private boolean missing;

    RailingConnections(BlockGetter view) {
        this.view = view;
        this.access = null;
    }

    RailingConnections(BookshelfDoorBlock.PanelAccess access) {
        this.view = null;
        this.access = access;
    }

    private BlockState at(BlockPos pos, int x, int y, int z) {
        probe.set(pos.getX()+x, pos.getY()+y, pos.getZ()+z);
        if (access != null) {
            if (!access.inBounds(probe)) return Blocks.VOID_AIR.defaultBlockState();
            if (access.loaded(probe)) return access.state(probe);
            missing = true;
            return Blocks.VOID_AIR.defaultBlockState();
        }
        if (view instanceof Level world && (!world.isInWorldBounds(probe) || !world.hasChunkAt(probe))) {
            return Blocks.VOID_AIR.defaultBlockState();
        }
        return view.getBlockState(probe);
    }

    private static boolean rail(BlockState state) {
        return state.getBlock() instanceof RailingBlock;
    }

    private static boolean matches(BlockState first, BlockState second) {
        return second.getBlock() instanceof RailingBlock rail
                && rail.style().equals(((RailingBlock) first.getBlock()).style());
    }

    private static boolean clear(BlockState state) {
        return state.is(Blocks.WATER) || state.isAir() && !state.is(Blocks.VOID_AIR);
    }

    // A column is a level termination only. The five-pixel insert reaches
    // ERYDON's fluted shafts. Narrower pillars may need up to three more.
    private static int columnExtension(BlockState state, boolean metal) {
        if (state == null || state.isAir() || rail(state)) return -1;
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        var path = id.getPath();
        if (id.getNamespace().equals("erydon")) {
            if (path.endsWith("_aged")) path = path.substring(0, path.length()-5);
            return path.endsWith("_column_circular") || path.endsWith("_column_square")
                    || path.endsWith("_column_gothic") ? 0 : -1;
        }
        if (!metal || !(path.endsWith("_column") || path.endsWith("_pillar")
                || path.equals("column") || path.equals("pillar"))) return -1;
        if (state.hasProperty(BlockStateProperties.AXIS) && state.getValue(BlockStateProperties.AXIS) != Direction.Axis.Y) return -1;
        if (id.getNamespace().equals("daedalon") && path.endsWith("_entasis_column")) return 0;
        var shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (shape.isEmpty()) return -1;
        var box = shape.bounds();
        if (box.minY > 0 || box.maxY < 1 || box.minX >= .5 || box.minZ >= .5 || box.maxX <= .5 || box.maxZ <= .5)
            return -1;
        double inset = Math.max(Math.max(box.minX, 1-box.maxX), Math.max(box.minZ, 1-box.maxZ));
        return Math.max(0, (int)Math.ceil(inset * 16) - 5);
    }

    private static boolean masonry(BlockState state, Direction side) {
        return state.getBlock() instanceof WallBlock || state.getBlock() instanceof FenceBlock
                || state.getBlock() instanceof IronBarsBlock
                || state.getBlock() instanceof FenceGateBlock && FenceGateBlock.connectsToDirection(state, side)
                || state.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    /** The preferred height change is the sum of the two half inclines. Allow
     * a half step at slab edges and corner stairs, but never jump between two
     * unrelated flat runs on adjacent floors. */
    private static int deviation(Profile here, Direction side, Profile there, int dy) {
        int rise = 8*dy + here.drop - there.drop;
        if (Math.abs(rise) > 8) return 9;
        if (here.uphill == null && there.uphill == null) {
            if (here.drop == there.drop) return dy == 0 ? 0 : 9;
            // Two flat seats may be nearly a block apart on one course,
            // or just an eighth apart on opposite sides of the course line.
            return here.odd() == there.odd() ? 0 : 9;
        }
        if (2*here.drop - rise > 16 || 2*there.drop + rise > 16) return 9;
        return Math.abs(rise - here.riseToEdge(side) - there.riseToEdge(side));
    }

    private record Links(int rails, int ends, int columns, long slopes, long obliques, int steps, int extensions) {
        int arms() { return rails | ends | columns; }

        int step(int arm) {
            return arm < 4 ? steps << (30 - 2*arm) >> 30 : 0;
        }

        BlockPos other(BlockPos pos, int arm) {
            return pos.offset(dx(arm), step(arm), dz(arm));
        }

        int continuing(Links adjacent) {
            // A post can become narrower or give way to a normal span in
            // the next tier. Cap those sections where their bars stop lining up.
            int same = arms() & adjacent.arms() & ~(columns ^ adjacent.columns);
            for (int bits = same; bits != 0; bits &= bits-1) {
                int i = Integer.numberOfTrailingZeros(bits);
                if (grade(slopes,obliques,i) != grade(adjacent.slopes,adjacent.obliques,i)
                        || (columns & 1 << i) != 0 && ((extensions ^ adjacent.extensions) & (3 << (2*i))) != 0)
                    same &= ~(1 << i);
            }
            return same;
        }

        boolean pier(Spacing spacing, BlockPos pos) {
            if (spacing == Spacing.NONE) return false;
            int arms = arms();
            int arm = Integer.numberOfTrailingZeros(arms);
            if (arms == 0) return true;
            boolean straight = arms == ((1 << arm) | (1 << (arm ^ 2)));
            if (!straight) return Integer.bitCount(arms) > 1 || spacing != Spacing.JOINTS_ONLY;
            // A change of grade is a joint even when both arms share one axis.
            if (grade(slopes,obliques,arm) != -grade(slopes,obliques,arm ^ 2)) return true;
            if (spacing == Spacing.JOINTS_ONLY) return false;
            // World coordinates keep the rhythm aligned on all levels of a
            // stack, through chunk borders and after a cut or paste.
            int along = Math.abs(dx(arm)) >= Math.abs(dz(arm)) ? pos.getX() : pos.getZ();
            return Math.floorDiv(along, arm >= 8 ? 2 : 1) % spacing.interval == 0;
        }
    }

    private Links links(BlockPos pos, BlockState state) {
        var profile = state.getValue(PROFILE);
        int rails = 0, masonry = 0, columns = 0, steps = 0, open = 0, extensions = 0;
        boolean metal = !((RailingBlock) state.getBlock()).timber();
        long slopes = 0, obliques = 0;
        for (int arm = 0; arm < 4; arm++) {
            var direction = Direction.from2DDataValue(arm ^ 2);
            int x = dx(arm), z = dz(arm), bit = 1 << arm;
            var level = at(pos, x, 0, z);
            BlockState lower = null;
            var other = matches(state, level) ? level.getValue(PROFILE) : null;
            int best = other == null ? 9 : deviation(profile, direction, other, 0);
            int dy = 0;
            // A flat route with another flat cell has a complete answer.
            if (best != 0) {
                for (int offset = 1; offset >= -1; offset -= 2) {
                    if (offset < 0 && profile.drop == 0) break;
                    var candidate = at(pos, x, offset, z);
                    if (offset < 0) lower = candidate;
                    if (!matches(state, candidate)) continue;
                    var target = candidate.getValue(PROFILE);
                    int cost = deviation(profile, direction, target, offset);
                    if (cost < best) {
                        best = cost;
                        other = target;
                        dy = offset;
                    }
                }
            }
            // A perpendicular landing can offer two equally close shelves.
            // The other end chooses its own level first too. Never leave an
            // unmatched half-arm from the adjacent tier through that joint.
            if (dy != 0 && best == 4) {
                var alternative = at(pos, 0, dy, 0);
                if (matches(state, alternative) && deviation(alternative.getValue(PROFILE), direction, other, 0) <= best) {
                    best = 9;
                }
            }
            if (best <= 4) {
                rails |= bit;
                slopes |= (8*dy + profile.drop - other.drop & 255L) << (8*arm);
                steps |= (dy & 3) << (2*arm);
            } else {
                // A dropped section can meet a shaft in the block below it.
                var adjacent = metal && clear(level) ? lower : level;
                int extra = columnExtension(adjacent, metal);
                if (extra >= 0) {
                    columns |= bit;
                    extensions |= extra << (2*arm);
                } else if (clear(level)) open |= bit;
                else if (!level.isAir() && !rail(level) && masonry(level, direction)) masonry |= bit;
            }
        }

        // Both ends use the same two clear cells for a 45 degree link. A
        // short route always wins over a longer bridge through that quadrant.
        int approaches = open | columns;
        for (int i = 0; i < 4; i++) {
            int sides = 1 << i | 1 << ((i+1) & 3);
            if ((approaches & sides) != sides) continue;
            var diagonal = at(pos, dx(4+i), 0, dz(4+i));
            if (matches(state, diagonal) && lateral(profile, diagonal.getValue(PROFILE), metal)) {
                rails |= 1 << (4+i);
                // Like the Georgian wall, a real diagonal takes precedence
                // over a column ending on either side of its approach.
                columns &= ~sides;
                slopes |= (profile.drop - diagonal.getValue(PROFILE).drop & 255L) << (8*(4+i));
            }
            else if ((open & sides) == sides && !diagonal.isAir()
                    && diagonal.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) {
                masonry |= 1 << (4+i);
            }
        }

        // Two along and one across. Exclude either intervening block, a
        // shorter parallel run at either end, and all inclined supports.
        if (profile.uphill == null) {
            for (int arm = 8; arm < 16; arm++) {
                int major = arm & 3;
                if ((open & 1 << major) == 0) continue;
                int x = dx(arm), z = dz(arm), u = dx(major), v = dz(major);
                int minor = (major + (arm < 12 ? 1 : 3)) & 3;
                if ((rails & 1 << minor) != 0) continue;
                var target = at(pos, x, 0, z);
                if (!matches(state, target) || target.getValue(PROFILE).uphill != null
                        || !lateral(profile, target.getValue(PROFILE), metal)) continue;
                if (!clear(at(pos, x-u, 0, z-v)) || rail(at(pos, 2*u, 0, 2*v))
                        || rail(at(pos, x-2*u, 0, z-2*v))) continue;
                rails |= 1 << arm;
                obliques |= (profile.drop - target.getValue(PROFILE).drop & 255L) << (8*(arm-8));
            }
        }

        // A wall beside a run should not sprout a row of perpendicular stubs.
        int route = rails | columns;
        if (Integer.bitCount(route) == 1) masonry &= 1 << (Integer.numberOfTrailingZeros(route) ^ 2);
        else if (route != 0) masonry = 0;
        return new Links(rails, masonry, columns, slopes, obliques, steps, extensions);
    }

    private static boolean lateral(Profile here, Profile there, boolean metal) {
        return here.drop == there.drop || metal && here.uphill == null && there.uphill == null && here.odd() == there.odd();
    }

    Layout layout(BlockPos pos, BlockState state) {
        var profile = state.getValue(PROFILE);
        var here = links(pos, state);
        var upper = at(pos, 0, 1, 0);
        var lower = at(pos, 0, -1, 0);
        if (((RailingBlock)state.getBlock()).timber()) {
            return wall(pos, state, here, !rail(upper), !rail(lower));
        }
        int above = matches(state, upper) ? here.continuing(links(pos.above(), upper)) : 0;
        int below = matches(state, lower) ? here.continuing(links(pos.below(), lower)) : 0;
        return new Layout(here.arms(), here.slopes, -profile.drop, !rail(upper), !rail(lower),
                here.pier(state.getValue(SPACING), pos), above, below, here.columns, here.obliques, here.extensions);
    }

    // ERYDON's authored wall transitions are anchored at the landings.
    // On a 45° stair the first level block supplies the onramp, and the
    // last tread supplies the offramp. Shallow flights alternate the two
    // models, leaving the uppermost shallow tread as a flat continuation.
    private Layout wall(BlockPos pos, BlockState state, Links links, boolean top, boolean bottom) {
        var profile = state.getValue(PROFILE);
        int shallow = 0, inclined = 0;
        long slopes = 0;
        for (int bits = links.rails & 15; bits != 0; bits &= bits - 1) {
            int arm = Integer.numberOfTrailingZeros(bits);
            int dy = links.step(arm);
            int rise = grade(links.slopes, links.obliques, arm);
            int grade;
            if (dy != 0) {
                var target = at(pos, dx(arm), dy, dz(arm)).getValue(PROFILE);
                boolean steep = profile.drop == 4 && profile.uphill != null
                        || target.drop == 4 && target.uphill != null;
                grade = dy * (steep ? 8 : 4);
            } else if (rise == 4 && (profile.drop == 6 || profile.uphill == null)) {
                var beyond = at(pos, 2*dx(arm), 1, 2*dz(arm));
                if (!matches(state, beyond) || beyond.getValue(PROFILE).drop != profile.drop) continue;
                grade = 4;
            } else if (rise == -4 && links.step(arm ^ 2) == 1) {
                grade = -4;
            } else continue;
            slopes |= (grade & 255L) << (8*arm);
            inclined |= 1 << arm;
            if (Math.abs(grade) == 4) shallow |= 1 << arm;
        }
        int base = inclined == 0 && profile.uphill == null ? -profile.drop : 0;
        if ((shallow == 5 || shallow == 10) && Integer.bitCount((int)slopes & 0x80808080) == 1) {
            base = profile.drop >= 4 ? -2 : 2;
        }
        boolean pier = links.pier(state.getValue(SPACING), pos);
        if (inclined != 0) {
            // The through-flight model owns its spindle. A branch or level
            // handoff can substitute one pier at the common joint.
            pier = (links.arms() & ~inclined) != 0 && state.getValue(SPACING) != Spacing.NONE;
        } else if (profile.drop == 2 && profile.uphill != null) {
            // ERYDON's final shallow tread receives the landing filler from
            // the previous section. Keep its border spindle clear of a pier.
            int downhill = profile.uphill.get2DDataValue();
            if (grade(links.slopes, links.obliques, downhill) == -4) pier = false;
        }
        return new Layout(links.arms(), slopes, base, top, bottom, pier, 0, 0, links.columns, 0, 0);
    }

    Spacing inherit(BlockPos pos, BlockState state) {
        var above = at(pos, 0, 1, 0);
        if (rail(above)) return above.getValue(SPACING);
        var route = links(pos, state);
        if (route.rails == 0) return state.getValue(SPACING);
        var other = route.other(pos, Integer.numberOfTrailingZeros(route.rails));
        return at(other, 0, 0, 0).getValue(SPACING);
    }

    private record Cell(BlockPos pos, BlockState state) {}

    boolean edit(BlockPos seed, Spacing next) {
        var initial = at(seed, 0, 0, 0);
        if (!rail(initial)) return false;
        var cells = new ArrayList<Cell>();
        var seen = new HashSet<BlockPos>();
        cells.add(new Cell(seed.immutable(), initial));
        seen.add(seed.immutable());
        for (int i = 0; i < cells.size(); i++) {
            var cell = cells.get(i);
            if (!access.mayModify(cell.pos)) return false;
            var route = links(cell.pos, cell.state);
            for (int bits = route.rails; bits != 0; bits &= bits-1) {
                var other = route.other(cell.pos, Integer.numberOfTrailingZeros(bits));
                if (seen.add(other)) cells.add(new Cell(other, access.state(other)));
            }
            for (int y = -1; y <= 1; y += 2) {
                var neighbour = at(cell.pos, 0, y, 0);
                if (rail(neighbour) && seen.add(probe.immutable())) cells.add(new Cell(probe.immutable(), neighbour));
            }
            if (missing) return false;
        }
        // Refresh old lawn and slab seats on a deliberate spacing edit. Work
        // upwards so every tier inherits the new seat without a world scan.
        cells.sort(Comparator.comparingInt(cell -> cell.pos.getY()));
        var planned = new HashMap<BlockPos, BlockState>();
        for (var cell : cells) {
            var target = cell.state.setValue(SPACING, next);
            if (!((RailingBlock) target.getBlock()).timber()) {
                var below = planned.get(cell.pos.below());
                if (below == null) below = at(cell.pos, 0, -1, 0);
                if (!below.isAir()) target = supported(target, below);
            }
            planned.put(cell.pos, target);
        }
        if (missing) return false;

        // Both spacing and height must succeed for the whole connected run.
        for (int i = 0; i < cells.size(); i++) {
            var cell = cells.get(i);
            var target = planned.get(cell.pos);
            if (cell.state == target) continue;
            if (access.loaded(cell.pos) && access.state(cell.pos) == cell.state
                    && access.set(cell.pos, target)) continue;
            for (int j = i-1; j >= 0; j--) {
                var old = cells.get(j);
                var applied = planned.get(old.pos);
                if (old.state != applied && access.loaded(old.pos)
                        && access.state(old.pos) == applied) access.set(old.pos, old.state);
            }
            return false;
        }
        return true;
    }
}

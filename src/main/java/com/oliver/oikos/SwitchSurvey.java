package com.oliver.oikos;

import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.util.StringRepresentable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** One bounded room survey per editor opening. No chunk loads and no background discovery. */
public final class SwitchSurvey {
    public static final int RADIUS = 18;
    public static final int MAX_FOUND = 256;
    private SwitchSurvey() {}

    public record Room(BlockPos origin, int floor, List<BlockPos> blocks, Map<BlockPos,Integer> edges) {
        /** Only the shell facing the camera comes away. Interior piers and furniture stay. */
        public boolean cut(BlockPos pos, int sides) {
            return sides != 0 && pos.getY() > floor
                    && (edges.getOrDefault(pos.atY(origin.getY()+1), 0) & sides) != 0;
        }
    }

    public static final int EAST = 1, WEST = 2, SOUTH = 4, NORTH = 8;
    private static final Direction[] SIDES = {Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH};

    private static boolean partition(BlockState state) {
        if (state.getBlock() instanceof WoodLayerBlock layer) return layer.kind() == WoodLayerBlock.Kind.VERTICAL;
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!id.getNamespace().equals("erydon")) return false;
        var name = id.getPath();
        if (name.endsWith("_layer_vertical") || name.contains("_window_")) return true;
        if (name.endsWith("_layer_multiface")) {
            for (var side : SIDES) {
                var property = state.getBlock().getStateDefinition().getProperty(side.getSerializedName());
                if (property != null && Boolean.TRUE.equals(state.getValue(property))) return true;
            }
        }
        return false;
    }

    static boolean wall(BlockGetter world, BlockPos pos, BlockState state) {
        if (state.isAir() || BookshelfDoorBlock.isOpen(state)) return false;
        var block = state.getBlock();
        if (block instanceof DoorBlock) return !state.getValue(DoorBlock.OPEN);
        return block instanceof BookshelfBlock || block instanceof PanelDoorBlock
                || block instanceof CabinetBlock || block instanceof PanellingBlock
                || block instanceof CofferedCeilingBlock || block instanceof TransparentBlock || block instanceof IronBarsBlock
                || partition(state) || state.isCollisionShapeFullBlock(world, pos);
    }

    public static Room room(BlockGetter world, BlockPos origin) {
        return room(world, origin, false);
    }

    // Walk the room at eye level. A pier can hide a whole bay from a single
    // sight line. Stay in the horizontal plane so a gap above a thin wall
    // cannot leak into the next room. Touch each loaded column only once.
    static Room room(BlockGetter world, BlockPos origin, boolean devicesOnly) {
        var eye = origin.above();
        int floor = origin.getY()-1;
        for (int d = 1; d <= 4; d++) {
            var below = origin.below(d);
            var state = JoineryBlock.read(world, below);
            if (state != null && !state.getCollisionShape(world, below).isEmpty()) {
                floor = below.getY();
                break;
            }
        }
        var interior = new ArrayList<BlockPos>();
        var seen = new HashSet<BlockPos>();
        var shell = new HashMap<BlockPos,Integer>();
        interior.add(eye);
        seen.add(eye);
        for (int i = 0; i < interior.size(); i++) {
            var from = interior.get(i);
            for (int side = 0; side < SIDES.length; side++) {
                var next = from.relative(SIDES[side]);
                if (next.distSqr(eye) > RADIUS * RADIUS) continue;
                if (seen.add(next)) {
                    var state = JoineryBlock.read(world, next);
                    if (state == null) continue;
                    if (wall(world, next, state)) shell.put(next, 1 << side);
                    else interior.add(next);
                } else if (shell.containsKey(next)) {
                    shell.put(next, shell.get(next) | (1 << side));
                }
            }
        }
        var blocks = new ArrayList<BlockPos>();
        var cursor = new BlockPos.MutableBlockPos();
        int limit = Math.min(origin.getY()+8, world.getMaxBuildHeight()-1);
        var roofs = new HashMap<BlockPos,Integer>();
        // Vaults often have a different height above every column. Stop at
        // the local roof, retaining lanterns and suspension in the openings.
        for (var column : interior) {
            for (int y = Math.max(floor, world.getMinBuildHeight()); y <= limit; y++) {
                cursor.set(column.getX(), y, column.getZ());
                var state = JoineryBlock.read(world, cursor);
                if (state == null || y > eye.getY() && roof(world, cursor, state)) {
                    roofs.put(column, y-1);
                    break;
                }
                if (!state.isAir() && (!devicesOnly || SwitchLights.candidate(state))) blocks.add(cursor.immutable());
            }
        }
        for (var entry : shell.entrySet()) {
            var column = entry.getKey();
            var wall = JoineryBlock.read(world, column);
            if (wall == null) continue;
            // A gap for a hanging light must not pull the roof back into
            // the picture on every wall. Use only the adjacent bays.
            int edge = entry.getValue(), highest = eye.getY();
            for (int i = 0; i < SIDES.length; i++) if ((edge & (1 << i)) != 0) {
                var neighbour = column.relative(SIDES[i].getOpposite());
                highest = Math.max(highest, roofs.getOrDefault(neighbour, limit));
            }
            // If we reached both sides of a pier, keep it in either view.
            if ((edge & (EAST|WEST)) == (EAST|WEST)) edge &= ~(EAST|WEST);
            if ((edge & (NORTH|SOUTH)) == (NORTH|SOUTH)) edge &= ~(NORTH|SOUTH);
            entry.setValue(edge);
            int base = partition(wall) ? floor + 1 : floor;
            for (int y = Math.max(base, world.getMinBuildHeight()); y <= highest; y++) {
                cursor.set(column.getX(), y, column.getZ());
                var state = JoineryBlock.read(world, cursor);
                if (state == null || state.isAir() || devicesOnly && !SwitchLights.candidate(state)) continue;
                if (y > eye.getY() && overhead(state)) continue;
                blocks.add(cursor.immutable());
            }
        }
        blocks.sort(java.util.Comparator.comparingDouble(p -> p.distSqr(origin)));
        return new Room(origin, floor, List.copyOf(blocks), Map.copyOf(shell));
    }

    private static boolean roof(BlockGetter world, BlockPos pos, BlockState state) {
        if (state.isAir() || SwitchLights.candidate(state)) return false;
        return state.isCollisionShapeFullBlock(world, pos) || overhead(state);
    }

    private static boolean overhead(BlockState state) {
        if (state.getBlock() instanceof CofferedCeilingBlock || state.getBlock() instanceof CorniceBlock) return true;
        if (state.hasProperty(BlockStateProperties.SLAB_TYPE) && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.TOP) return true;
        if (LayerSupport.depth(state) != 0) {
            Boolean top = LayerSupport.top(state);
            if (top != null) return top;
        }
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        var name = id.getPath();
        if (id.getNamespace().equals("themelios")) return name.contains("_cornice_");
        if (!id.getNamespace().equals("erydon")) return false;
        if (name.contains("ceiling_coffered_") || SpotlightMount.helper(state)) return true;
        if (name.startsWith("cover_") && state.hasProperty(BlockStateProperties.FACING))
            return state.getValue(BlockStateProperties.FACING) == Direction.UP;
        if (name.contains("_arch_")) {
            var arrangement = state.getBlock().getStateDefinition().getProperty("arr");
            return arrangement != null && state.getValue(arrangement) instanceof StringRepresentable section
                    && section.getSerializedName().contains("top");
        }
        return name.contains("_slope_") && state.hasProperty(BlockStateProperties.HALF)
                && state.getValue(BlockStateProperties.HALF) == Half.TOP;
    }

    public static Map<BlockPos,BlockPos> discover(Level world, BlockPos origin) {
        // The server walks the same footprint but retains only device cells.
        return devices(room(world, origin, true), pos -> SwitchLights.resolve(world, pos));
    }

    static Map<BlockPos,BlockPos> devices(Room room, Function<BlockPos,SwitchLights.Fixture> resolve) {
        var result = new LinkedHashMap<BlockPos,BlockPos>();
        var panels = new HashSet<BlockPos>();
        var present = new HashSet<>(room.blocks());
        for (var pos : room.blocks()) {
            if (panels.contains(pos)) continue;
            var fixture = resolve.apply(pos);
            if (fixture == null) continue;
            panels.addAll(fixture.panel());
            var key = fixture.anchor();
            if (result.containsKey(key) || !SwitchNetwork.inReach(room.origin(), key)) continue;
            // Pin a wide blind or rack at its nearest visible section.
            var body = fixture.panel().isEmpty() ? fixture.bottom() : pos;
            if (present.contains(body) && SwitchNetwork.inReach(room.origin(), body)) result.put(key, body);
            if (result.size() >= MAX_FOUND) break;
        }
        return result;
    }
}

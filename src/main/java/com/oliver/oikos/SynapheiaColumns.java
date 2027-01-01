package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.function.BiConsumer;

/**
 * Select the vertical models once after a bulk edit which bypasses neighbour
 * updates. A column belongs to one chunk, even across section boundaries.
 * The saved part also controls paired doors, individual displays and inlays.
 */
public final class SynapheiaColumns {
    private final BitSet dirty = new BitSet();
    private final HashSet<BlockPos> joinery = new HashSet<>();
    private final int bottom, height;
    private LevelChunkSection previous;
    private int sectionBase;

    public SynapheiaColumns(int bottom, int height) {
        this.bottom = bottom;
        this.height = height;
    }

    public static boolean grouped(BlockState state) {
        return state.getBlock() instanceof CabinetBlock || state.getBlock() instanceof PanellingBlock
                || state.getBlock() instanceof PanelDoorBlock || state.getBlock() instanceof JoineryBlock
                || state.getBlock() instanceof RailingBlock || state.getBlock() instanceof SpiralStairBlock;
    }

    // ERYDON owns its masonry layout. Only the adjacent Oikos doors need a refresh.
    public static boolean tracked(BlockState state) {
        return grouped(state) || ArchDoorEvents.relevant(state);
    }

    // Axiom also bypasses the update from a replaced slab or stair to
    // the railing immediately above it. Look only within this column.
    public static boolean supportsRailing(LevelChunk chunk, LevelChunkSection section, int x, int y, int z) {
        if (y < 15) return section.getBlockState(x,y+1,z).getBlock() instanceof RailingBlock;
        var sections = chunk.getSections();
        for (int i=0; i+1<sections.length; i++) {
            if (sections[i] == section) return sections[i+1].getBlockState(x,0,z).getBlock() instanceof RailingBlock;
        }
        return false;
    }

    public void mark(LevelChunk chunk, LevelChunkSection section, int x, int y, int z, BlockState old, BlockState next) {
        if (section != previous) {
            var sections = chunk.getSections();
            int index = 0;
            while (index < sections.length && sections[index] != section) index++;
            if (index == sections.length) return;
            sectionBase = index << 4;
            previous = section;
        }
        mark(x, sectionBase + y, z);
        boolean join = old.getBlock() instanceof JoineryBlock || next.getBlock() instanceof JoineryBlock;
        if (!join && !ArchDoorEvents.relevant(old) && !ArchDoorEvents.relevant(next)) return;
        var pos = new BlockPos(chunk.getPos().getMinBlockX() + x, bottom + sectionBase + y,
                chunk.getPos().getMinBlockZ() + z);
        if (join) markJoinery(pos);
        if (chunk.getLevel() instanceof ServerLevel world) ArchDoorEvents.changed(world, pos, old, next);
    }

    void markJoinery(BlockPos edited) {
        joinery.add(edited.immutable());
        for (var dir : net.minecraft.core.Direction.values()) joinery.add(edited.relative(dir));
    }

    // Section-local X/Z and height above the world floor. Include both sides
    // of a cut, even when the edited cells are now air.
    void mark(int x, int level, int z) {
        int base = (z * 16 + x) * height;
        dirty.set(base + Math.max(0, level - 1), base + Math.min(height, level + 2));
    }

    public void finish(LevelChunk chunk) {
        var world = chunk.getLevel();
        apply(chunk, chunk.getPos(), (pos, state) -> world.setBlock(pos, state,
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
        applyJoinery(world, (pos, state) -> world.setBlock(pos, state,
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
    }

    // An arch may cross a chunk boundary. Reassemble each affected cluster
    // once, including pieces on either side of a bulk removal.
    void applyJoinery(BlockGetter world, BiConsumer<BlockPos,BlockState> write) {
        if (joinery.isEmpty()) return;
        var visited = new HashSet<BlockPos>();
        for (var pos : joinery) {
            if (visited.contains(pos)) continue;
            var state = JoineryBlock.read(world,pos);
            if (state != null && state.getBlock() instanceof JoineryBlock frame)
                frame.reflow(world,pos,state,visited,write);
        }
    }

    void apply(BlockGetter view, ChunkPos chunk, BiConsumer<BlockPos, BlockState> write) {
        var probe = new BlockPos.MutableBlockPos();
        var run = new ArrayList<BlockState>();
        for (int bit = dirty.nextSetBit(0); bit >= 0; ) {
            int column = bit / height;
            int x = chunk.getMinBlockX() + (column & 15), z = chunk.getMinBlockZ() + (column >> 4);
            int first = bottom + bit % height;
            var state = view.getBlockState(probe.set(x, first, z));
            if (!grouped(state) || state.getBlock() instanceof JoineryBlock) {
                bit = dirty.nextSetBit(bit + 1);
                continue;
            }
            if (state.getBlock() instanceof RailingBlock) {
                // Start at the first disturbed rail. Each layer receives
                // the updated support without re-reading the lower stack.
                var below = first == bottom ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()
                        : view.getBlockState(probe.setY(first - 1));
                int end = first;
                while (state.getBlock() instanceof RailingBlock) {
                    var joined = RailingBlock.supported(state, below);
                    if (joined != state) write.accept(new BlockPos(x, end, z), joined);
                    below = joined;
                    if (++end >= bottom + height) break;
                    state = view.getBlockState(probe.setY(end));
                }
                bit = dirty.nextSetBit(column * height + end - bottom);
                continue;
            }
            while (first > bottom && matches(state, view.getBlockState(probe.setY(first - 1)))) first--;
            run.clear();
            int end = first;
            while (end < bottom + height) {
                var next = view.getBlockState(probe.setY(end));
                if (!matches(state, next)) break;
                run.add(next);
                end++;
            }
            for (int i = 0; i < run.size(); i++) {
                var old = run.get(i);
                BlockState above = i + 1 < run.size() ? run.get(i + 1) : null;
                var joined = old.getBlock() instanceof SpiralStairBlock
                        ? SpiralStairBlock.select(old, run.get(0), i, above == null)
                        : old.getBlock() instanceof CabinetBlock
                        ? CabinetBlock.select(old, above, i > 0, above != null, i > 1, i + 2 < run.size())
                        : PanellingBlock.select(old, above, i > 0, above != null, i > 1, i + 2 < run.size());
                if (joined != old) write.accept(new BlockPos(x, first + i, z), joined);
            }
            // Skip every edited cell in this run. No repeated scans from the base.
            bit = dirty.nextSetBit(column * height + end - bottom);
        }
    }

    private static boolean matches(BlockState state, BlockState other) {
        if (state.getBlock() instanceof SpiralStairBlock) return other.getBlock() instanceof SpiralStairBlock;
        if (state.getBlock() instanceof PanelDoorBlock) return BookshelfDoorBlock.samePanel(state, other);
        return state.getBlock() instanceof CabinetBlock ? CabinetBlock.matches(state, other)
                : PanellingBlock.matches(state, other);
    }
}

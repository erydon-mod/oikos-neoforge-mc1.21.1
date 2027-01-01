package com.oliver.oikos;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;

/** Coalesce edits until both layers have settled. No world reads in block or chunk callbacks. */
public final class ArchDoorEvents {
    private static final Map<ServerLevel, ArchDoorEvents> WORLDS = new WeakHashMap<>();
    private final Set<ChunkPos> loads = new HashSet<>();
    private final Map<Long, Map<BlockPos, UUID>> waiting = new HashMap<>();
    private Map<BlockPos, UUID> seeds = new HashMap<>();

    static void register() {
        ServerWorldEvents.UNLOAD.register((server, world) -> WORLDS.remove(world));
        ServerChunkEvents.CHUNK_LOAD.register((world, chunk) -> queue(world).loads.add(chunk.getPos()));
        ServerChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> queue(world).unload(chunk.getPos()));
        ServerTickEvents.END_WORLD_TICK.register(world -> queue(world).flush(world));
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, entity) -> {
            if (world instanceof ServerLevel server && relevant(state) && server.getServer().isSameThread())
                queue(server).mark(pos, state, player.getUUID());
        });
    }

    private static ArchDoorEvents queue(ServerLevel world) {
        return WORLDS.computeIfAbsent(world, ignored -> new ArchDoorEvents());
    }

    static void placed(ServerLevel world, BlockPos pos, Player player) {
        if (!world.getServer().isSameThread()) return;
        // An infill update in the same tick must not erase the placing player.
        var seeds = queue(world).seeds;
        if (player == null) seeds.putIfAbsent(pos.immutable(), null);
        else seeds.put(pos.immutable(), player.getUUID());
    }

    // Avoid registry lookups for unrelated changes, including ordinary facing blocks.
    static boolean relevant(BlockState state) {
        return state.getBlock() instanceof PanelDoorBlock
                || state.getBlock() instanceof HorizontalDirectionalBlock && ArchDoorFit.isArch(state);
    }

    public static void changed(ServerLevel world, BlockPos pos, BlockState before, BlockState after) {
        if (before == after) return;
        boolean old = relevant(before), next = relevant(after);
        if (!old && !next) return;
        // Repeated open, part or fitted updates never change the footprint.
        if (before.getBlock() instanceof PanelDoorBlock && BookshelfDoorBlock.samePanel(before, after)) return;
        if (!world.getServer().isSameThread()) return;
        var queue = queue(world);
        if (old) queue.mark(pos, before, null);
        if (next && (!after.is(before.getBlock()) || before.getValue(FACING) != after.getValue(FACING)))
            queue.mark(pos, after, null);
    }

    void mark(BlockPos pos, BlockState state, UUID player) {
        var front = state.getValue(FACING);
        if (state.getBlock() instanceof PanelDoorBlock) {
            plane(pos.immutable(), front, player);
        } else {
            // An extra arch cell just outside a once-complete door also invalidates it.
            plane(pos.relative(front), front, player);
            plane(pos.relative(front.getOpposite()), front, player);
        }
    }

    private void plane(BlockPos pos, Direction front, UUID player) {
        seeds.putIfAbsent(pos, player);
        seeds.putIfAbsent(pos.above(), player);
        seeds.putIfAbsent(pos.below(), player);
        seeds.putIfAbsent(pos.relative(front.getClockWise()), player);
        seeds.putIfAbsent(pos.relative(front.getCounterClockWise()), player);
    }

    private void unload(ChunkPos pos) {
        loads.remove(pos);
        // A future load of the owner's own chunk will rediscover it.
        waiting.values().removeIf(retry -> {
            retry.keySet().removeIf(seed -> ChunkPos.asLong(seed) == pos.toLong());
            return retry.isEmpty();
        });
    }

    void scan(LevelChunkSection section, ChunkPos pos, int bottom) {
        if (section.hasOnlyAir() || !section.maybeHas(s -> s.getBlock() instanceof PanelDoorBlock)) return;
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            if (section.getBlockState(x, y, z).getBlock() instanceof PanelDoorBlock)
                seeds.putIfAbsent(new BlockPos(pos.getMinBlockX() + x, bottom + y, pos.getMinBlockZ() + z), null);
        }
    }

    Map<BlockPos, UUID> takeSeeds() {
        var batch = seeds;
        seeds = new HashMap<>();
        return batch;
    }

    private void flush(ServerLevel world) {
        if (loads.isEmpty() && seeds.isEmpty()) return;
        for (var iterator = loads.iterator(); iterator.hasNext();) {
            var pos = iterator.next();
            var chunk = world.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) continue;
            iterator.remove();
            var retry = waiting.remove(pos.toLong());
            if (retry != null) retry.forEach(seeds::putIfAbsent);
            var sections = chunk.getSections();
            for (int i = 0; i < sections.length; i++) scan(sections[i], pos, chunk.getMinBuildHeight() + i * 16);
        }
        if (seeds.isEmpty()) return;
        var batch = takeSeeds();
        var visited = new HashSet<BlockPos>();
        // Run guarded placements before anonymous neighbours of the same panel.
        for (var entry : batch.entrySet()) if (entry.getValue() != null)
            refresh(world, entry.getKey(), entry.getValue(), visited);
        for (var entry : batch.entrySet()) if (entry.getValue() == null)
            refresh(world, entry.getKey(), null, visited);
    }

    private void refresh(ServerLevel world, BlockPos pos, UUID placer, Set<BlockPos> visited) {
        if (visited.contains(pos) || !world.isInWorldBounds(pos)) return;
        var chunk = world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || !(chunk.getBlockState(pos).getBlock() instanceof PanelDoorBlock)) return;
        var player = placer == null ? null : world.getPlayerByUUID(placer);
        var panel = new BookshelfDoorBlock.ServerPanel(world, player, true);
        ArchDoorFit.refresh(new Access(panel, pos, placer, waiting), pos, visited);
    }

    // A ticket can exist while the chunk is still being built. Only read a ready chunk.
    private record Access(BookshelfDoorBlock.ServerPanel panel, BlockPos seed, UUID placer,
                          Map<Long, Map<BlockPos, UUID>> waiting) implements BookshelfDoorBlock.PanelAccess {
        public boolean inBounds(BlockPos pos) { return panel.inBounds(pos); }
        public boolean loaded(BlockPos pos) {
            if (panel.loaded(pos) && panel.world().getChunkSource()
                    .getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null) return true;
            waiting.computeIfAbsent(ChunkPos.asLong(pos), ignored -> new HashMap<>()).putIfAbsent(seed, placer);
            return false;
        }
        public BlockState state(BlockPos pos) {
            return panel.world().getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4).getBlockState(pos);
        }
        public boolean mayModify(BlockPos pos) { return placer == null || panel.player() != null && panel.mayModify(pos); }
        public boolean occupied(AABB box) { return panel.occupied(box); }
        public boolean set(BlockPos pos, BlockState state) { return panel.set(pos, state); }
    }
}

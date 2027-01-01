package com.oliver.oikos.client;

import com.oliver.oikos.RailingBlock;
import com.oliver.oikos.PictureLightBlock;
import com.oliver.oikos.SinkProjection;
import com.oliver.oikos.SofaBlock;
import com.oliver.oikos.SpiralStairBlock;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.chunk.LevelChunk;

/** Client-thread section hints for projecting rails, stairs, taps and sofa backs. No chunk loads or block
 * scans. A removal may leave a harmless extra candidate until chunk unload. */
public final class RailingSections {
    private static final LongOpenHashSet SECTIONS = new LongOpenHashSet();
    // Sofa backs only cross the cell directly above. Keep their sections
    // out of the wider search used for spiral stairs and oblique railings.
    private static final LongOpenHashSet SOFAS = new LongOpenHashSet();
    private static BlockGetter owner;

    private RailingSections() {}

    static void register() {
        ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> {
            use(world);
            index(chunk, true);
        });
        ClientChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> {
            if (world == owner) index(chunk, false);
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> use(client.level));
    }

    static void use(BlockGetter world) {
        if (world == owner) return;
        owner = world;
        SECTIONS.clear();
        SOFAS.clear();
    }

    private static void index(LevelChunk chunk, boolean loaded) {
        var sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            long id = SectionPos.asLong(chunk.getPos().x, chunk.getSectionYFromSectionIndex(i), chunk.getPos().z);
            var section = sections[i];
            if (loaded && !section.hasOnlyAir() && section.maybeHas(s ->
                    s.getBlock() instanceof RailingBlock || s.getBlock() instanceof SpiralStairBlock
                            || SinkProjection.above(s) || PictureLightBlock.grand(s))) {
                SECTIONS.add(id);
            } else SECTIONS.remove(id);
            if (loaded && !section.hasOnlyAir() && section.maybeHas(RailingSections::highBack)) SOFAS.add(id);
            else SOFAS.remove(id);
        }
    }

    private static boolean highBack(BlockState state) {
        return state.getBlock() instanceof SofaBlock sofa && !sofa.style().equals("georgian");
    }

    static boolean sofaBelow(BlockGetter world, BlockPos cell) {
        return world == owner && !SOFAS.isEmpty() && SOFAS.contains(SectionPos.asLong(
                cell.getX() >> 4, (cell.getY() - 1) >> 4, cell.getZ() >> 4));
    }

    static void sofaChanged(BlockGetter world, BlockPos pos, BlockState state) {
        if (!highBack(state)) return;
        use(world);
        SOFAS.add(SectionPos.asLong(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4));
    }

    static boolean near(BlockGetter world, BlockPos pos) {
        if (world != owner || SECTIONS.isEmpty()) return false;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        for (int sx = (x-1)>>4; sx <= (x+1)>>4; sx++)
            for (int sy = (y-1)>>4; sy <= (y+1)>>4; sy++)
                for (int sz = (z-1)>>4; sz <= (z+1)>>4; sz++)
                    if (SECTIONS.contains(SectionPos.asLong(sx, sy, sz))) return true;
        return false;
    }

    private static boolean crossesExtraSection(int coordinate) {
        int local = coordinate & 15;
        return local == 1 || local == 14;
    }

    static void mark(BlockGetter world, BlockPos pos) {
        use(world);
        SECTIONS.add(SectionPos.asLong(pos.getX()>>4, pos.getY()>>4, pos.getZ()>>4));
    }

    public static void changed(ClientLevel world, BlockPos pos, BlockState before, BlockState after) {
        if (before == after) return;
        sofaChanged(world, pos, after);
        if (after.getBlock() instanceof SpiralStairBlock || SinkProjection.above(after)
                || PictureLightBlock.grand(after)) mark(world, pos);
        if (after.getBlock() instanceof RailingBlock) {
            mark(world, pos);
            // Spacing and stair profiles all use the same JSON model.
            if (before.is(after.getBlock())) world.sendBlockUpdated(pos, before, after, Block.UPDATE_CLIENTS);
        }
        redraw(world, pos, (x,y,z) -> Minecraft.getInstance().levelRenderer.setSectionDirty(x,y,z));
    }

    interface Redraw { void schedule(int x, int y, int z); }

    static void redraw(BlockGetter world, BlockPos pos, Redraw refresh) {
        if (SECTIONS.isEmpty() || world != owner) return;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        if (!crossesExtraSection(x) && !crossesExtraSection(y) && !crossesExtraSection(z)) return;
        // Ordinary edits already refresh the immediately touching sections.
        // Oblique endpoints and their supports can be two cells away.
        for (int sx = (x-2)>>4; sx <= (x+2)>>4; sx++) {
            for (int sy = (y-2)>>4; sy <= (y+2)>>4; sy++) {
                for (int sz = (z-2)>>4; sz <= (z+2)>>4; sz++) {
                    if (sx >= (x-1)>>4 && sx <= (x+1)>>4 && sy >= (y-1)>>4 && sy <= (y+1)>>4
                            && sz >= (z-1)>>4 && sz <= (z+1)>>4) continue;
                    if (SECTIONS.contains(SectionPos.asLong(sx,sy,sz)))
                        refresh.schedule(sx,sy,sz);
                }
            }
        }
    }
}

package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
import static org.junit.jupiter.api.Assertions.*;

class ArchDoorEventsTest {
    @BeforeAll static void register() { BookshelfBlockTest.registerFurniture(); }

    @Test void changesReachBothFacesAndThePerimeterButNoUnrelatedPlanes() {
        var events = new ArchDoorEvents();
        var pos = new BlockPos(-16, 64, 15);
        var arch = Oikos.JOINERY.get("oak_gothic_arch").defaultBlockState();
        var door = Oikos.PANEL_DOORS.get(0).defaultBlockState();
        assertTrue(ArchDoorEvents.relevant(arch));
        assertTrue(ArchDoorEvents.relevant(door));
        assertFalse(ArchDoorEvents.relevant(Oikos.JOINERY.get("oak_gothic_alcove").defaultBlockState()));
        assertFalse(ArchDoorEvents.relevant(Blocks.STONE.defaultBlockState()));
        for (var front : Direction.Plane.HORIZONTAL) {
            events.mark(pos, arch.setValue(FACING, front), null);
            events.mark(pos, arch.setValue(FACING, front.getOpposite()), null);
            var both = events.takeSeeds().keySet();
            assertEquals(10, both.size());
            for (var side : new Direction[]{front, front.getOpposite()}) {
                var at = pos.relative(side);
                var mutable = at.mutable();
                var player = new UUID(1, 2);
                events.mark(mutable, door.setValue(FACING, side), null);
                events.mark(mutable, door.setValue(FACING, side), player);
                events.mark(mutable, door.setValue(FACING, side), null);
                mutable.set(BlockPos.ZERO);
                var plane = events.takeSeeds();
                assertEquals(Set.of(at, at.above(), at.below(), at.relative(front.getClockWise()),
                        at.relative(front.getCounterClockWise())), plane.keySet());
                assertTrue(both.containsAll(plane.keySet()));
                assertTrue(plane.values().stream().allMatch(player::equals));
            }
        }
        assertTrue(events.takeSeeds().isEmpty());
    }

    @Test void loadScanFindsOnlySavedPanelsIncludingFittedOnesAtChunkEdges() {
        var events = new ArchDoorEvents();
        var chunk = new ChunkPos(-1, 2);
        var section = new LevelChunkSection(new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(),
                PalettedContainer.Strategy.SECTION_STATES), null);
        section.setBlockState(1, 2, 3, Blocks.STONE.defaultBlockState());
        events.scan(section, chunk, -32);
        assertTrue(events.takeSeeds().isEmpty());
        var door = Oikos.PANEL_DOORS.get(0).defaultBlockState();
        section.setBlockState(0, 0, 15, door);
        section.setBlockState(15, 15, 0, door.setValue(PanelDoorBlock.FITTED, PanelDoorBlock.Fit.STANDARD));
        events.scan(section, chunk, -32);
        assertEquals(Set.of(new BlockPos(-16, -32, 47), new BlockPos(-1, -17, 32)), events.takeSeeds().keySet());
    }
}

package com.oliver.oikos;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static com.oliver.oikos.BathroomBlock.BathTap;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BathTapBoundaryTest {
    @BeforeAll static void register() { BookshelfBlockTest.registerFurniture(); }

    @Test void aTapAtTheChunkEdgeCannotWaitForTheMissingNeighbour() {
        var world = mock(ServerLevel.class);
        var server = mock(MinecraftServer.class);
        var chunks = mock(ServerChunkCache.class);
        var loaded = mock(LevelChunk.class);
        var origin = new BlockPos(15, 63, 0);
        var state = Oikos.BATHROOMS.stream().filter(b -> b.fixture() == BathroomBlock.Fixture.BATH)
                .findFirst().orElseThrow().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH);
        when(world.getServer()).thenReturn(server);
        when(world.isInWorldBounds(any(BlockPos.class))).thenReturn(true);
        when(world.getChunkSource()).thenReturn(chunks);
        when(server.isSameThread()).thenReturn(true);
        when(chunks.getChunkNow(0, 0)).thenReturn(loaded);
        when(loaded.getBlockState(any(BlockPos.class))).thenReturn(Blocks.AIR.defaultBlockState());
        assertTimeout(Duration.ofSeconds(2), () -> assertEquals(BathTap.CENTRE, BathTap.at(world, origin, state)));
        verify(chunks).getChunkNow(1, 0);
        verify(chunks).getChunkNow(0, 0);
        when(server.isSameThread()).thenReturn(false);
        assertTimeout(Duration.ofSeconds(2), () -> assertEquals(BathTap.CENTRE, BathTap.at(world, origin, state)));
        verifyNoMoreInteractions(chunks);
        verify(world, never()).getBlockState(any(BlockPos.class));
    }
}

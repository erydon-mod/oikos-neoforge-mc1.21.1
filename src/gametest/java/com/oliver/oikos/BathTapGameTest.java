package com.oliver.oikos;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/** Exercise the production lookup on the server thread without forcing chunks or editing terrain. */
@GameTestHolder("oikos")
@PrefixGameTestTemplate(false)
public final class BathTapGameTest {
    @GameTest(template = "empty")
    public void unloadedEdge(GameTestHelper test) {
        var world = test.getLevel();
        var chunks = world.getChunkSource();
        var start = test.absolutePos(new BlockPos(1, 1, 1));
        int x = start.getX() >> 4;
        int z = start.getZ() >> 4;
        if (chunks.getChunkNow(x, z) == null) throw new AssertionError("Missing GameTest chunk");
        for (int i = 0; i < 256 && chunks.getChunkNow(x + 1, z) != null; i++) x++;
        if (chunks.getChunkNow(x + 1, z) != null) throw new AssertionError("No unloaded edge");
        var edge = new BlockPos(16 * x + 15, start.getY(), start.getZ());
        var state = Oikos.BATHROOMS.stream().filter(b -> b.fixture() == BathroomBlock.Fixture.BATH)
                .findFirst().orElseThrow().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH);
        long before = System.nanoTime();
        for (int i = 0; i < 256; i++) {
            if (BathroomBlock.BathTap.at(world, edge, state) != BathroomBlock.BathTap.CENTRE) {
                throw new AssertionError("Unexpected tap over a missing neighbour");
            }
        }
        long elapsed = System.nanoTime() - before;
        if (chunks.getChunkNow(x + 1, z) != null) throw new AssertionError("Tap loaded a neighbour");
        System.out.println("256 Oikos bath tap edge lookups took " + elapsed + " ns");
        if (elapsed > 2_000_000_000L) throw new AssertionError("Tap stalled the server thread");
        String report = System.getProperty("oikos.bathTapReport");
        if (report != null) {
            try {
                java.nio.file.Files.writeString(java.nio.file.Path.of(report), "256 " + elapsed);
            } catch (java.io.IOException error) {
                throw new java.io.UncheckedIOException(error);
            }
        }
        test.succeed();
    }
}

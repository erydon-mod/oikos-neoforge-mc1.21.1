package com.oliver.oikos;

import com.oliver.oikos.client.BreakParticles;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.EmptyBlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BreakParticlesTest {
    @BeforeAll
    static void register() {
        BookshelfBlockTest.registerFurniture();
    }

    @Test
    void onlyFurnitureGetsOneBudgetRegardlessOfPose() {
        assertFalse(BreakParticles.handles(Blocks.STONE.defaultBlockState()));
        assertFalse(BreakParticles.handles(Blocks.BOOKSHELF.defaultBlockState()));
        for (var id : BuiltInRegistries.BLOCK.keySet()) {
            if (!id.getNamespace().equals("oikos")) continue;
            var block = BuiltInRegistries.BLOCK.get(id);
            for (var state : block.getStateDefinition().getPossibleStates()) {
                assertTrue(BreakParticles.handles(state), state::toString);
                var outline = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                int count = count(state, outline);
                if (block instanceof JoineryBlock && outline.isEmpty()) {
                    assertEquals(0, count, state::toString);
                    continue;
                }
                boolean paired = block instanceof ChairBlock || block instanceof DressingTableBlock
                        || block instanceof BathroomBlock && BathroomBlock.isPaired(state);
                assertTrue(count > 0 && count <= (paired ? 8 : 16), state::toString);
            }
        }
    }

    @Test
    void emptyAndHighlyFragmentedOutlinesRespectTheSameLimit() {
        var state = Oikos.TABLES.get(0).defaultBlockState();
        assertEquals(0, count(state, Shapes.empty()));
        assertEquals(16, count(state, Shapes.block()));
        var shape = Shapes.empty();
        for (int i = 0; i < 32; i++) {
            double x = (i % 8) / 8.0, z = (i / 8) / 4.0;
            shape = Shapes.or(shape, Shapes.box(x, 0, z, x + .0625, 1, z + .125));
        }
        assertEquals(32, shape.toAabbs().size());
        assertEquals(16, count(state, shape));
    }

    @Test
    void thinOffsetOutlinesKeepTheirPositionAndVanillaOutwardVelocities() {
        var panel = Oikos.PANELLING.get(0).defaultBlockState();
        var shape = Shapes.box(.875, .25, -.125, 1, .75, .875);
        var bounds = shape.bounds();
        BreakParticles.emit(panel, shape, (x, y, z, vx, vy, vz) -> {
            assertTrue(bounds.contains(x, y, z));
            assertEquals((x - bounds.minX) / bounds.getXsize() - .5, vx);
            assertEquals((y - bounds.minY) / bounds.getYsize() - .5, vy);
            assertEquals((z - bounds.minZ) / bounds.getZsize() - .5, vz);
        });
    }

    private static int count(BlockState state, VoxelShape shape) {
        int[] count = {0};
        BreakParticles.emit(state, shape, (x, y, z, vx, vy, vz) -> count[0]++);
        return count[0];
    }
}

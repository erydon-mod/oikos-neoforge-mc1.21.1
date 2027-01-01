package com.oliver.oikos.client;

import com.oliver.oikos.LightFixture;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.PictureLightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GrandCandelabraLightingTest {
    private static BlockState grand;

    @BeforeAll
    static void prepare() {
        PictureLightingTest.prepare();
        var desk = Oikos.LIGHTS.stream().filter(b -> b.fixture() == LightFixture.GOTHIC_DESK)
                .findFirst().orElseThrow();
        grand = desk.defaultBlockState().setValue(PictureLightBlock.CANDLE_SIZE, PictureLightBlock.Size.GRAND);
    }

    @Test
    void sevenFlamesGiveOneSoftSourceCentredOnTheTapers() {
        var scene = new PictureLightingTest.Scene();
        var large = grand.setValue(PictureLightBlock.CANDLE_SIZE, PictureLightBlock.Size.LARGE);
        var old = PictureLighting.describe(scene, BlockPos.ZERO, large);
        var lamp = PictureLighting.describe(scene, BlockPos.ZERO, grand);
        assertEquals(.5, lamp.origin().x);
        assertEquals(.5, lamp.origin().z);
        double meanHeight = (81.957 + 2 * (72.4961 + 64.4961 + 56.4961)) / 7;
        double radius = Math.sqrt(2 * (13 * 13 + 26.5 * 26.5 + 40 * 40) / 7);
        assertEquals(meanHeight / 64, lamp.origin().y, .05 / 64);
        assertEquals(radius / 64, lamp.cone().x, .01 / 64);
        assertEquals(4.75f, lamp.cone().y);
        assertEquals(.5f, lamp.cone().z);
        assertTrue(-lamp.cone().w > 3 * -old.cone().w);
        assertEquals(6, lamp.texels());

        scene.blocks.put(BlockPos.ZERO.below(), Blocks.OAK_SLAB.defaultBlockState());
        var lowered = PictureLighting.describe(scene, BlockPos.ZERO, grand);
        assertEquals(.5, lamp.origin().y - lowered.origin().y);
    }

    @Test
    void allSevenWicksContributeAcrossTheFourAnimationPhases() {
        var scene = new PictureLightingTest.Scene();
        int seen = 0;
        for (int x = 0; x < 64 && seen != 15; x++) {
            var pos = new BlockPos(x, 64, 0);
            int start = CandleFlicker.phase(pos);
            if ((seen & (1 << start)) != 0) continue;
            seen |= 1 << start;
            var weights = PictureLighting.describe(scene, pos, grand).optics();
            for (int i = 0; i < 4; i++) {
                assertEquals(i == 3 ? 1f / 7 : 2f / 7, weights.get((start + i) & 3));
            }
        }
        assertEquals(15, seen);
    }

    @Test
    void gridAndShadowsReachTheOuterEdgeInEveryDirection() {
        var pos = new BlockPos(15, 63, -16);
        var scene = new PictureLightingTest.Scene();
        var lamp = PictureLighting.describe(scene, pos, grand);
        var corner = pos.offset(-40, -40, -40);
        var grid = new LightGrid();
        grid.pack(List.of(lamp), corner);
        double reach = lamp.cone().y;
        for (var direction : Direction.values()) {
            var end = lamp.origin().relative(direction, reach - 1d / 256);
            var cell = BlockPos.containing(end.subtract(Vec3.atLowerCornerOf(corner)).scale(.4));
            int index = cell.getX() + 32 * cell.getY() + 1024 * cell.getZ();
            assertEquals(1, grid.pixels().get(4 * index + 1), direction::toString);
            var far = BlockPos.containing(end);
            assertTrue(lamp.affectedBy(far), direction::toString);
            scene.blocks.put(far, Blocks.STONE.defaultBlockState());
            var blocked = PictureLighting.describe(scene, pos, grand);
            float packed = blocked.data().get(direction.getAxis().ordinal() + 1, 0);
            assertTrue(packed > 0, direction::toString);
            if (direction.getAxisDirection() == Direction.AxisDirection.POSITIVE)
                assertEquals(reach, PictureLightingTest.shadowMax(packed), direction::toString);
            else assertEquals(-reach, PictureLightingTest.shadowMin(packed), direction::toString);
            scene.blocks.clear();
        }
    }
}

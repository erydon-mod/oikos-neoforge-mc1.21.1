package com.oliver.oikos.client;

import com.oliver.oikos.DoorSwing;
import com.oliver.oikos.HingeMotion;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.world.level.block.state.BlockState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.DoubleSummaryStatistics;
import java.util.List;

import static com.oliver.oikos.BookshelfDoorBlock.*;
import static com.oliver.oikos.client.BookshelfPreviewTest.*;
import static org.junit.jupiter.api.Assertions.*;

class DoorAnimationsTest {
    @Test
    void sevenTickSwingInterpolatesAndCanReverseWithoutJumping() {
        var opening = HingeMotion.begin(30, true, null);
        assertEquals(0, opening.progress(30, 0));
        assertEquals(.5, opening.progress(33, .5f));
        assertFalse(opening.done(36));
        assertTrue(opening.done(37));
        assertEquals(1, opening.progress(37, 0));
        var closing = HingeMotion.begin(35, false, opening);
        assertEquals(opening.progress(35, 0), closing.progress(35, 0));
        assertEquals(opening.progress(33, .5f), closing.progress(36, .5f), 1e-6);
        assertTrue(closing.done(40));
        assertEquals(0, closing.progress(40, 0));
        var reopen = HingeMotion.begin(37, true, closing);
        assertEquals(closing.progress(37, 0), reopen.progress(37, 0));
        assertEquals(1, reopen.progress(41, 0), 1e-6);
        assertEquals(1, HingeMotion.begin(40, false, null).progress(40, 0));
    }

    @Test
    void bookRowsAreSharedOnlyWithinOneAtlasAndPose() {
        withAtlas(sprites -> {
            var renderer = IndigoRenderer.INSTANCE;
            var poses = new DoorLeaves.Rows(renderer);
            var bank = banks(Binding.LEATHER, sprites).get(Direction.NORTH).books();
            Mesh row = bank[0].upper();
            var first = poses.posed(row, DoorSwing.WIDE, Direction.NORTH, true, false);
            assertSame(first, poses.posed(row, DoorSwing.WIDE, Direction.NORTH, true, false));
            assertNotSame(first, poses.posed(row, DoorSwing.WIDE, Direction.SOUTH, true, false));
            assertNotSame(first, poses.posed(row, DoorSwing.WIDE, Direction.NORTH, true, true));
            assertNotSame(first, poses.posed(row, DoorSwing.WIDE, Direction.NORTH, false, false));
            assertNotSame(first, poses.posed(row, DoorSwing.NARROW, Direction.NORTH, true, false));
            assertNotSame(first, poses.posed(bank[1].upper(), DoorSwing.WIDE, Direction.NORTH, true, false));
            assertNotSame(first, new DoorLeaves.Rows(renderer).posed(row, DoorSwing.WIDE, Direction.NORTH, true, false));
        });
    }

    @Test
    void movingLeavesRetainOneDeepBankAndAPolishedBackOnTheirPhysicalHinges() {
        withAtlas(sprites -> {
            var renderer = IndigoRenderer.INSTANCE;
            var tiles = Arrays.copyOf(sprites, BOOKS);
            for (Binding binding : Binding.values()) {
                var banks = banks(binding, sprites);
                for (String wood : List.of("walnut", "oak", "ebony")) {
                    String id = binding.id(wood);
                    var leaves = new DoorLeaves(bake(id + "_door", Direction.NORTH, tiles[0]), renderer,
                            tiles, banks.get(Direction.NORTH).inDoor(renderer, Direction.NORTH),
                            bake("door_pull", Direction.NORTH, sprites[BRASS]));
                    var open = new OpenDoorModel(bake(id + "_door_open", Direction.NORTH, tiles[0]),
                            renderer, tiles, leaves);
                    var state = binding.door(wood).defaultBlockState().setValue(OPEN, true);
                    for (Direction front : Direction.Plane.HORIZONTAL) {
                        for (boolean reversed : List.of(false, true)) {
                            var cell = state.setValue(FACING, front).setValue(SWING_BACK, reversed);
                            for (int jambs : List.of(LEFT, RIGHT, LEFT | RIGHT)) {
                                int mask = jambs | BOTTOM;
                                var leaf = open.movingLeaf(renderer, cell, new BlockPos(-16, 64, 15), mask);
                                for (float progress : new float[]{0, .25f, .5f, .75f, 1}) {
                                    measure(cell, leaf, jambs, progress);
                                }
                            }
                        }
                    }
                }
            }
        });
    }

    // Project the transformed vertices onto the independently expected
    // axes. No scaling or shearing is allowed during the swing.
    private static void measure(BlockState state, Mesh mesh, int mask, float progress) {
        boolean narrow = mask == (LEFT | RIGHT);
        Direction outward = openingSide(state);
        Direction jamb = narrow ? outward.getClockWise()
                : mask == LEFT ? state.getValue(FACING).getClockWise() : state.getValue(FACING).getCounterClockWise();
        double a = Math.toRadians((narrow ? 90 : 60) * progress);
        var transforms = new PoseStack();
        DoorLeaves.pose(transforms, state, mask, progress);
        var span = new DoubleSummaryStatistics();
        var depth = new DoubleSummaryStatistics();
        var books = new DoubleSummaryStatistics();
        int[] backing = {0};
        var v = new Vector3f();
        mesh.forEach(q -> {
            int slot = (int) ((q.u(0) + q.u(1) + q.u(2) + q.u(3)) * SLOTS / 4);
            boolean rear = slot < BOOKS;
            for (int i = 0; i < 4; i++) {
                v.set(q.x(i), q.y(i), q.z(i)).mulPosition(transforms.last().pose());
                double dx = 64 * v.x - 32, dz = 64 * v.z - 32;
                double across = 29 - dx * jamb.getStepX() - dz * jamb.getStepZ();
                double out = dx * outward.getStepX() + dz * outward.getStepZ() - 32 + 16 * (1 - progress);
                span.accept(across * Math.cos(a) + out * Math.sin(a));
                double d = out * Math.cos(a) - across * Math.sin(a);
                depth.accept(d);
                double fromFront = state.getValue(SWING_BACK) ? d : 16-d;
                if (slot >= BOOKS && slot != BRASS) books.accept(fromFront);
                rear &= Math.abs(fromFront - 15.5) < .002;
                assertEquals(q.y(i), v.y, 1e-6);
            }
            if (rear) backing[0]++;
        });
        assertTrue(books.getMin() > 0 && books.getMax() >= 11.99 && books.getMax() <= 13.501);
        assertEquals(1, backing[0]);
        assertEquals(0, span.getMin(), .002);
        assertEquals(narrow ? 58 : 61, span.getMax(), .002);
        assertEquals(0, depth.getMin(), .002);
        assertEquals(16, depth.getMax(), .002);
    }
}

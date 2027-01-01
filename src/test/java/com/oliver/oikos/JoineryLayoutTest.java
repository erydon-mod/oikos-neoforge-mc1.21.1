package com.oliver.oikos;

import com.oliver.oikos.client.DoorTargeting;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.NbtOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.BlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LAYERS;
import static org.junit.jupiter.api.Assertions.*;

public class JoineryLayoutTest {
    private static final BlockPos BASE = new BlockPos(-16,64,15);
    private static final List<PanelDoorBlock.Mount> ARCH_OFFSETS = List.of(
            PanelDoorBlock.Mount.ARCH, PanelDoorBlock.Mount.REVEAL, PanelDoorBlock.Mount.ARCH_CENTRE);

    @BeforeAll static void register() { BookshelfBlockTest.registerFurniture(); }

    public static Map<BlockPos, BlockState> arch(String name, Direction front) {
        return new Wall(name, front, 2, 3).cells;
    }

    public static Map<BlockPos, BlockState> alcove(String name, Direction front, int width, int height) {
        return new Wall(name, front, width, height).cells;
    }

    private static class Wall implements BlockGetter, BookshelfDoorBlock.PanelAccess {
        final Map<BlockPos,BlockState> cells = new HashMap<>();
        final JoineryBlock frame;
        final BlockState old;
        final Direction across;
        BlockPos denied, failed, unloaded;

        Wall(String name, Direction front, int width, int height) {
            frame = (JoineryBlock) Oikos.JOINERY.get(name);
            old = frame.defaultBlockState().setValue(FACING,front);
            across = front.getCounterClockWise();
            for (int x=0;x<width;x++) for (int y=0;y<height;y++) cells.put(pos(x,y),old);
            reflow();
        }

        BlockPos pos(int x, int y) { return BASE.relative(across,x).above(y); }
        void reflow() { frame.reflow(this, BASE, state(BASE), new HashSet<>(), cells::put); }
        List<String> names(int x, int y) {
            return List.of(frame.meshes(frame.index(state(pos(x,y)))));
        }
        public int getMinBuildHeight() { return -64; }
        public int getHeight() { return 384; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public FluidState getFluidState(BlockPos pos) { return state(pos).getFluidState(); }
        public BlockState getBlockState(BlockPos pos) { return state(pos); }
        public BlockState state(BlockPos pos) {
            assertTrue(loaded(pos));
            return cells.getOrDefault(pos,Blocks.AIR.defaultBlockState());
        }
        public boolean inBounds(BlockPos pos) { return !isOutsideBuildHeight(pos); }
        public boolean loaded(BlockPos pos) { return !pos.equals(unloaded); }
        public boolean mayModify(BlockPos pos) { return !pos.equals(denied); }
        public boolean occupied(AABB box) { return false; }
        public boolean set(BlockPos pos, BlockState next) {
            if (pos.equals(failed)) return false;
            cells.put(pos,next);
            return true;
        }
    }

    @Test void aSingleGeorgianLeafFoldsClearOfThePassage() {
        for (var front : Direction.Plane.HORIZONTAL) {
            var wall = new Wall("walnut_georgian_arch", front, 1, 3);
            var leaf = Oikos.PANEL_DOORS.get(0).defaultBlockState().setValue(FACING, front)
                    .setValue(PanelDoorBlock.OFFSET, PanelDoorBlock.Mount.ARCH).setValue(BookshelfDoorBlock.OPEN, true);
            var pos = BASE.relative(front);
            for (int y = 0; y < 3; y++) wall.cells.put(pos.above(y), leaf);
            var middle = Vec3.atBottomCenterOf(pos);
            var player = new AABB(middle.x-.3, middle.y, middle.z-.3, middle.x+.3, middle.y+1.8, middle.z+.3)
                    .inflate(Math.abs(front.getStepX())*1.2, 0, Math.abs(front.getStepZ())*1.2);
            for (int y = 0; y < 2; y++) for (var at : List.of(BASE.above(y),pos.above(y))) {
                for (var box : wall.state(at).getCollisionShape(wall,at).toAabbs())
                    assertFalse(box.move(at).intersects(player));
            }
            var ray = Vec3.atCenterOf(pos).relative(front.getClockWise(), 24/64.);
            var tip = leaf.getCollisionShape(wall,pos).clip(ray.relative(front,2), ray.relative(front,-2), pos);
            assertNotNull(tip);
            assertEquals(0, tip.getLocation().distanceTo(ray.relative(front,(32-9)/64.)), 1e-6);
        }
    }

    @Test void insetDoorHingesClearTheAuthoredPillarsFromFootToCrown() {
        var widths = Map.of("modern",new int[]{11,16,21,26,31}, "gothic",new int[]{6,10,13,16,19},
                "georgian",new int[]{11,11,11,11,11});
        for (var front : Direction.Plane.HORIZONTAL) for (var entry : widths.entrySet()) {
            for (var offset : ARCH_OFFSETS) for (int w = 2; w <= 6; w++) {
                var wall = new Wall("oak_" + entry.getKey() + "_arch", front, w, 6);
                int depth = offset == PanelDoorBlock.Mount.ARCH && entry.getKey().equals("georgian") ? 64 : offset.depth;
                var leaf = Oikos.PANEL_DOORS.get(0).defaultBlockState().setValue(FACING, front)
                        .setValue(PanelDoorBlock.OFFSET, offset).setValue(BookshelfDoorBlock.OPEN, true);
                for (int y = 0; y < 6; y++) for (int x = 0; x < w; x++) {
                    wall.cells.put(wall.pos(x,y).relative(front), leaf);
                }
                for (int y = 0; y < 6; y++) for (int x : new int[]{0,w-1}) {
                    var pos = wall.pos(x,y).relative(front);
                    int mask = BookshelfDoorBlock.frameMask(leaf, wall, pos);
                    int rim = PanelDoorBlock.rim(wall, pos, leaf, mask);
                    assertEquals(entry.getValue()[w-2], rim, entry.getKey());
                    var outside = x == 0 ? wall.across.getOpposite() : wall.across;
                    assertEquals(depth, PanelDoorBlock.depth(wall, pos, leaf));
                    // Sight along the folded leaf. Its rear edge is the hinge on the closed timber face.
                    var point = Vec3.atCenterOf(pos).relative(outside,(32-rim-4)/64.);
                    var hinge = point.relative(front,(36 - depth)/64.);
                    var tip = hinge.relative(front,(64-rim)/64.);
                    var shape = leaf.getCollisionShape(wall,pos);
                    var rear = shape.clip(point.relative(front,-2), point.relative(front,2), pos);
                    var near = shape.clip(point.relative(front,2), point.relative(front,-2), pos);
                    assertNotNull(rear);
                    assertNotNull(near);
                    assertEquals(0, hinge.distanceTo(rear.getLocation()), 1e-6);
                    assertEquals(0, tip.distanceTo(near.getLocation()), 1e-6);
                }
            }
        }
    }

    @Test void authoredSectionsIncludeGeorgianCapsMantelStubsAndTwoDoubleAlcoves() {
        for (var front : Direction.Plane.HORIZONTAL) {
            var wall = new Wall("oak_georgian_arch",front,6,4);
            assertEquals(List.of("arch_georgian/width6_top_row0_column5_turned"),wall.names(0,3));
            assertEquals(List.of("arch_georgian/width6_top_row1_column0_turned"),wall.names(5,2));
            assertEquals(List.of("arch_georgian/middle_right_turned"),wall.names(0,1));
            assertEquals(List.of("arch_georgian/base_right_turned"),wall.names(0,0));
            assertTrue(wall.names(1,0).isEmpty());
            var fire = new Wall("walnut_gothic_surround",front,4,4);
            assertEquals(List.of("surround_gothic_ornate/corbel_lh", "surround_gothic_ornate/mantel_stub_rh"),
                    fire.names(0,3));
            assertEquals(List.of("surround_gothic_ornate/hearth"),fire.names(1,0));
            fire.cells.remove(fire.pos(2,0));
            fire.reflow();
            assertTrue(fire.names(1,0).isEmpty());
            assertEquals(List.of("surround_gothic_ornate/plinth_lh"),fire.names(0,0));
            var niches = new Wall("walnut_modern_alcove",front,7,3);
            assertTrue(niches.names(1,2).contains("alcove_modern/triple_top_center"));
            assertEquals(niches.names(3,2), niches.names(5,2));
            assertTrue(niches.names(4,2).contains("alcove_modern/double_top_right"));
            assertTrue(niches.names(6,2).contains("alcove_modern/double_top_right"));
        }
    }

    @Test void savedArchRevealAndArchCentreRemainDistinct() {
        var lookup = BuiltInRegistries.BLOCK.asLookup();
        for (var door : Oikos.PANEL_DOORS) for (var state : door.getStateDefinition().getPossibleStates()) {
            var saved = NbtUtils.writeBlockState(state);
            assertSame(state, NbtUtils.readBlockState(lookup, saved));
            if (state.getValue(PanelDoorBlock.OFFSET) != PanelDoorBlock.Mount.ARCH) continue;
            var properties = saved.getCompound("Properties");
            assertEquals("arch", properties.getString("offset"));
            assertEquals(68, state.getValue(PanelDoorBlock.OFFSET).depth);
            properties.putString("offset", "reveal");
            var reveal = state.setValue(PanelDoorBlock.OFFSET, PanelDoorBlock.Mount.REVEAL);
            assertSame(reveal, NbtUtils.readBlockState(lookup, saved));
            assertSame(reveal, BlockState.CODEC.parse(NbtOps.INSTANCE, saved).result().orElseThrow());
            assertEquals(73, reveal.getValue(PanelDoorBlock.OFFSET).depth);
            properties.putString("offset", "arch_centre");
            assertEquals(96, NbtUtils.readBlockState(lookup, saved).getValue(PanelDoorBlock.OFFSET).depth);
        }
    }

    @Test void everyArchLeavesTheDoorReachableFromBothSides() {
        for (var front : Direction.Plane.HORIZONTAL) for (var door : Oikos.PANEL_DOORS)
                for (var offset : ARCH_OFFSETS) {
            var wall = new Wall(door.wood()+"_"+door.style()+"_arch",front,3,4);
            var passage = wall.pos(1,1);
            var owner = passage.relative(front);
            // The occupied arch cell is never replaced. Mount the whole door from the row in front.
            var arch = wall.state(passage);
            var placed = door.placement(wall, owner, front, front);
            wall.cells.put(owner, placed);
            wall.cells.put(owner.above(), door.placement(wall, owner.above(), Direction.UP, front));
            assertTrue(BookshelfDoorBlock.editPanel(wall, owner, placed.setValue(PanelDoorBlock.OFFSET, offset)));
            assertSame(arch, wall.state(passage));
            assertEquals(offset, wall.state(owner.above()).getValue(PanelDoorBlock.OFFSET));
            // Depth in 64ths from the door's outer block boundary. The Georgian plinth projects 4/64.
            int timber = switch (offset) {
                case ARCH -> door.style().equals("georgian") ? 60 : 64;
                case REVEAL -> 69;
                case ARCH_CENTRE -> 92;
                default -> throw new AssertionError(offset);
            };
            assertEquals(timber+4, PanelDoorBlock.depth(wall,owner,wall.state(owner)));
            var centre = Vec3.atCenterOf(passage);
            assertTrue(wall.state(passage).getShape(wall,passage).isEmpty());
            for (var side : List.of(front,front.getOpposite())) {
                var eye = centre.relative(side,2);
                var end = centre.relative(side,-2);
                var miss = BlockHitResult.miss(end,side,BlockPos.containing(end));
                var hit = DoorTargeting.pick(wall,eye,miss,null);
                assertEquals(owner,hit.getBlockPos());
                assertEquals(side,hit.getDirection());
                int hitDepth = timber + (side == front ? 0 : 8);
                var expected = Vec3.atCenterOf(owner).relative(front, .5 - hitDepth / 64.0);
                assertEquals(0, expected.distanceTo(hit.getLocation()), 1e-6);
                var collision = wall.state(owner).getCollisionShape(wall,owner).clip(eye,end,owner);
                assertNotNull(collision);
                assertEquals(0, expected.distanceTo(collision.getLocation()), 1e-6);
                var packet = DoorTargeting.interactionHit(wall,hit);
                assertEquals(owner,packet.getBlockPos());
                var bounded = Vec3.atCenterOf(owner).relative(front, .5 - Math.min(hitDepth,64) / 64.0);
                assertEquals(0, bounded.distanceTo(packet.getLocation()), 1e-6);
            }
        }
    }

    @Test void axiomCutsAndRejoinsAnArchAcrossAChunkEdge() {
        var wall = new Wall("oak_georgian_arch", Direction.NORTH, 5, 4);
        var initial = Map.copyOf(wall.cells);
        var edits = new SynapheiaColumns(wall.getMinBuildHeight(),wall.getHeight());
        for (int y=0;y<4;y++) {
            var at = wall.pos(2,y);
            wall.cells.remove(at);
            edits.markJoinery(at);
        }
        edits.applyJoinery(wall,wall.cells::put);
        assertEquals(List.of("arch_georgian/width2_top_row0_column1_turned"),wall.names(0,3));
        assertEquals(wall.names(0,3), wall.names(3,3));
        for (int y=0;y<4;y++) wall.cells.put(wall.pos(2,y),wall.old);
        edits.applyJoinery(wall,wall.cells::put);
        assertEquals(initial, wall.cells);
    }

    @Test void anArchLayerExtendsOnItsEdgesAndGrowsOnlyAtTheTarget() {
        for (String wood : Oikos.WOODS) for (String style : List.of("modern","georgian","gothic")) {
            String name = wood + "_" + style + "_arch";
            var solid = Oikos.JOINERY.get(name);
            var frame = (JoineryBlock) Oikos.JOINERY.get(name + "_layer");
            var item = frame.asItem().getDefaultInstance();
            assertFalse(solid.defaultBlockState().hasProperty(LAYERS));
            assertFalse(Oikos.JOINERY.get(wood + "_" + style + "_alcove").defaultBlockState().hasProperty(LAYERS));
            assertFalse(ArchDoorFit.isArch(frame.defaultBlockState()));
            for (var front : Direction.Plane.HORIZONTAL) {
                var initial = frame.placement(front, front.getClockWise(), Blocks.STONE.defaultBlockState());
                assertEquals(1, initial.getValue(LAYERS));
                assertEquals(front, initial.getValue(FACING));
                var state = initial;
                for (int i = 1; i < 8; i++) {
                    var next = initial.setValue(LAYERS, i + 1);
                    for (var side : Direction.values()) {
                        assertSame(side == front ? next : null, frame.grow(state, side, item, true, false));
                        assertNull(frame.grow(state, side, item, true, true));
                        assertNull(frame.grow(state, side, item, false, true));
                        assertNull(frame.grow(state, side, item, false, false));
                        assertNull(frame.grow(state, side, solid.asItem().getDefaultInstance(), true, false));
                        if (side.getAxis() != front.getAxis()) assertSame(initial, frame.placement(side, front, state));
                    }
                    state = next;
                }
                assertNull(frame.grow(state, front, item, true, false));
                assertNull(frame.grow(state, front, item, true, true));
            }
        }
    }

    @Test void eachSectionKeepsItsThicknessThroughLayoutEditsAndStructureTransforms() {
        for (var style : List.of("modern", "gothic", "georgian")) for (var front : Direction.Plane.HORIZONTAL) {
            for (int width = 1; width <= 6; width++) {
                var full = new Wall("oak_" + style + "_arch", front, width, 6);
                var wall = new Wall("oak_" + style + "_arch_layer", front, width, 6);
                for (int x = 0; x < width; x++) for (int y = 0; y < 6; y++)
                    wall.cells.put(wall.pos(x,y), wall.old.setValue(LAYERS, (x + y) % 8 + 1));
                var edit = new SynapheiaColumns(wall.getMinBuildHeight(), wall.getHeight());
                edit.markJoinery(BASE);
                edit.applyJoinery(wall, wall.cells::put);
                for (int x = 0; x < width; x++) for (int y = 0; y < 6; y++) {
                    var at = wall.pos(x,y);
                    var state = wall.state(at);
                    int depth = (x + y) % 8 + 1;
                    assertEquals(depth, state.getValue(LAYERS));
                    assertEquals(full.names(x,y), wall.names(x,y));
                    var rotated = state.rotate(Rotation.CLOCKWISE_90);
                    assertSame(state.setValue(FACING, front.getClockWise()), rotated);
                    for (var mirror : List.of(Mirror.FRONT_BACK, Mirror.LEFT_RIGHT)) {
                        var reflected = state.mirror(mirror);
                        assertEquals(mirror.mirror(front), reflected.getValue(FACING));
                        assertEquals(wall.names(width - 1 - x,y), List.of(wall.frame.meshes(wall.frame.index(reflected))));
                        assertSame(state, reflected.mirror(mirror));
                    }
                    for (boolean shadow : List.of(false,true)) {
                        var baseline = shadow ? JoineryBlock.shadow(full.state(at), full, at)
                                : full.state(at).getCollisionShape(full, at);
                        var actual = shadow ? JoineryBlock.shadow(state, wall, at) : state.getCollisionShape(wall, at);
                        if (!shadow) assertSame(actual, state.getOcclusionShape(wall, at));
                        assertEquals(baseline.isEmpty(), actual.isEmpty());
                        if (actual.isEmpty()) continue;
                        var axis = front.getAxis();
                        double anchor = front.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 0 : 1;
                        assertEquals(anchor + (baseline.min(axis)-anchor)*depth/8, actual.min(axis), 1.e-8);
                        assertEquals(anchor + (baseline.max(axis)-anchor)*depth/8, actual.max(axis), 1.e-8);
                        assertEquals(baseline.max(Direction.Axis.Y), actual.max(Direction.Axis.Y));
                        if (depth == 8) assertSame(baseline, actual);
                    }
                }
            }
        }
    }

    @Test void aTurnReversesTheWholeArchAndPreflightsTheFarJamb() {
        for (var front : Direction.Plane.HORIZONTAL) for (String form : List.of("arch","arch_layer","surround","alcove")) {
            var wall = new Wall("walnut_gothic_"+form,front,3,5);
            var original = Map.copyOf(wall.cells);
            var old = wall.names(2,4);
            var turn = front.getClockWise();
            wall.denied = wall.pos(2,0);
            assertFalse(wall.frame.editFacing(wall,BASE,turn));
            wall.denied = null;
            wall.unloaded = wall.pos(3,4);
            assertFalse(wall.frame.editFacing(wall,BASE,turn));
            wall.unloaded = null;
            wall.failed = wall.pos(2,2);
            assertFalse(wall.frame.editFacing(wall,BASE,turn));
            assertEquals(original,wall.cells);
            wall.failed = null;
            assertTrue(wall.frame.editFacing(wall,BASE,turn));
            assertTrue(wall.cells.values().stream().allMatch(state -> state.getValue(FACING)==front.getOpposite()));
            assertEquals(old,wall.names(0,4));
            assertTrue(wall.frame.editFacing(wall,BASE,turn));
            assertEquals(original,wall.cells);

            var pillar = new Wall("walnut_gothic_"+form,front,1,8);
            assertTrue(pillar.frame.editFacing(pillar,BASE,turn));
            assertTrue(pillar.cells.values().stream().allMatch(state -> state.getValue(FACING)==turn));
        }
    }
}

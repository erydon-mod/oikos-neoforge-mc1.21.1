package com.oliver.oikos.client;

import com.oliver.oikos.Oikos;
import com.oliver.oikos.LightFixture;
import com.oliver.oikos.PictureLightBlock;
import com.oliver.oikos.options.OptionPolicy;
import com.oliver.oikos.RailingBlock;
import com.oliver.oikos.SofaBlock;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.BlockGetter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class RailingSectionsTest {
    private static final BlockPos P = new BlockPos(15,64,-16);

    @BeforeAll static void init() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (Oikos.RAILINGS.isEmpty()) new Oikos().onInitialize();
    }

    @AfterEach void reset() { RailingSections.use(null); }

    static final class Scene implements BlockGetter {
        final HashMap<BlockPos,BlockState> cells = new HashMap<>();
        public int getHeight() { return 384; }
        public int getMinBuildHeight() { return -64; }
        public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        public BlockState getBlockState(BlockPos pos) { return cells.getOrDefault(pos,Blocks.AIR.defaultBlockState()); }
        public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        void rail(BlockPos pos, BlockState state) {
            cells.put(pos,state);
            RailingSections.mark(this,pos);
        }
        BlockHitResult pick(double x, double y) {
            Vec3 from = Vec3.atLowerCornerOf(P).add(x,y,-2);
            Vec3 to = from.add(0,0,5);
            return DoorTargeting.pick(this, from, BlockHitResult.miss(to,Direction.SOUTH,BlockPos.containing(to)), null);
        }
    }

    @Test void grandCandelabraUsesOneOwnerForTheCrownAndOverhangingCandles() {
        var world = new Scene();
        var block = Oikos.LIGHTS.stream().filter(l -> l.fixture() == LightFixture.GOTHIC_DESK)
                .findFirst().orElseThrow();
        var single = block.defaultBlockState();
        var property = PictureLightBlock.CANDLE_SIZE;
        var large = single.cycle(property);
        var grand = large.cycle(property);
        assertTrue(PictureLightBlock.large(large));
        assertTrue(PictureLightBlock.grand(grand));
        assertSame(single, grand.cycle(property));
        world.rail(P, grand);
        assertEquals(java.util.List.of(single, large, grand), OptionPolicy.choices(world, P, grand, property));
        assertTrue(block.projects(grand, -1, 0));
        assertFalse(block.projects(large, -1, 0));
        for (var hit : new BlockHitResult[]{world.pick(.5, 1.2), world.pick(.5 + 13d/64, 1.1),
                world.pick(.5 + 40d/64, .8), world.pick(.5 - 40d/64, .8)}) {
            assertEquals(HitResult.Type.BLOCK, hit.getType());
            assertEquals(P, hit.getBlockPos());
            assertEquals(P, DoorTargeting.interactionHit(world, hit).getBlockPos());
        }
        assertEquals(HitResult.Type.MISS, world.pick(.5 + 34d/64, .92).getType());
        assertEquals(1, world.cells.size());
    }

    @Test void aLoweredTwoByOneSpanCanBePickedOutsideBothOwnerCells() {
        var world = new Scene();
        var slab = Oikos.RAILINGS.get(0).defaultBlockState().setValue(RailingBlock.PROFILE,RailingBlock.Profile.HALF);
        world.rail(P,slab);
        world.rail(P.offset(2,0,1),slab);
        var hit = world.pick(1.51,-.35);
        assertEquals(HitResult.Type.BLOCK,hit.getType());
        assertEquals(P,hit.getBlockPos());
        var interaction = DoorTargeting.interactionHit(world,hit);
        assertEquals(P.getX()+1,interaction.getLocation().x);
        assertEquals(P.getY(),interaction.getLocation().y);
        assertEquals(hit.getDirection(),interaction.getDirection());
    }

    @Test void risingLandingCanBePickedInTheCellAboveIt() {
        var world = new Scene();
        var rail = Oikos.RAILINGS.get(3).defaultBlockState();
        world.rail(P, rail);
        world.rail(P.east().above(), rail.setValue(RailingBlock.PROFILE,RailingBlock.Profile.STEEP_EAST));
        var hit = world.pick(.9,1.15);
        assertEquals(HitResult.Type.BLOCK,hit.getType());
        assertEquals(P,hit.getBlockPos());
    }

    @Test void everyLayerCanBePickedBelowItsOwnerAndReturnsTheCorrectUsePosition() {
        for (int layers=1;layers<8;layers++) {
            var world = new Scene();
            var surface = Oikos.POLISHED.get("oak_polished_layer").defaultBlockState()
                    .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LAYERS,layers);
            world.cells.put(P.below(),surface);
            world.rail(P,RailingBlock.supported(Oikos.RAILINGS.get(0).defaultBlockState(),surface));
            var hit = world.pick(.5, layers/8.-1 + .05);
            assertEquals(HitResult.Type.BLOCK,hit.getType());
            assertEquals(P,hit.getBlockPos());
            assertEquals(P.getY(), DoorTargeting.interactionHit(world,hit).getLocation().y);
        }
    }

    @Test void onlyHighSofaBacksCanBePickedAcrossASectionBoundary() {
        var owner = P.below();
        for (String style : new String[]{"modern", "gothic", "georgian"}) {
            var sofa = Oikos.SOFAS.stream().filter(b -> b.style().equals(style)).findFirst().orElseThrow();
            var world = new Scene();
            for (var front : Direction.Plane.HORIZONTAL) {
                var state = sofa.defaultBlockState().setValue(SofaBlock.FACING, front);
                world.cells.put(owner, state);
                RailingSections.sofaChanged(world, owner, state);
                assertFalse(RailingSections.near(world, P)); // no diagonal searches for a sofa
                assertFalse(RailingSections.sofaBelow(world, P.east()));
                assertEquals(!style.equals("georgian"), RailingSections.sofaBelow(world, P));
                var target = Vec3.atCenterOf(P).with(Direction.Axis.Y,
                        P.getY() + (style.equals("gothic") ? 34 : 1) / 64.0);
                var eye = target.relative(front, 2);
                var end = target.relative(front, -2);
                var miss = BlockHitResult.miss(end, front.getOpposite(), BlockPos.containing(end));
                var hit = DoorTargeting.pick(world, eye, miss, null);
                if (style.equals("georgian")) {
                    assertSame(miss, hit);
                    continue;
                }
                assertEquals(HitResult.Type.BLOCK, hit.getType());
                assertEquals(owner, hit.getBlockPos());
                assertEquals(P, BlockPos.containing(hit.getLocation()));
                assertEquals(front, hit.getDirection());
                assertEquals(target.y, hit.getLocation().y);
                var packet = DoorTargeting.interactionHit(world, hit);
                assertEquals(owner, packet.getBlockPos());
                assertEquals(front, packet.getDirection());
                assertEquals((double) P.getY(), packet.getLocation().y);
                assertSame(packet, DoorTargeting.interactionHit(world, packet));
                var wall = new BlockHitResult(target.relative(front, .5), front, P, false);
                assertSame(wall, DoorTargeting.pick(world, eye, wall, null));
            }
        }
    }

    @Test void obliqueChangesRefreshOnlyAdditionalSectionsWithRails() {
        var world = new Scene();
        var sections = new HashSet<BlockPos>();
        RailingSections.Redraw redraw = (x,y,z) -> sections.add(new BlockPos(x,y,z));
        RailingSections.mark(world, P);
        assertTrue(RailingSections.near(world,P.east().below()));
        assertFalse(RailingSections.near(world,P.east(2)));
        RailingSections.redraw(world, P.east(), redraw);
        assertTrue(sections.isEmpty());
        RailingSections.redraw(world, P.east(2).south(), redraw);
        assertEquals(java.util.Set.of(new BlockPos(0,4,-1)),sections);
        RailingSections.use(new Scene());
        assertFalse(RailingSections.near(world,P));
    }
}

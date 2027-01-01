package com.oliver.oikos.client;

import com.oliver.oikos.SwitchSurvey;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SwitchRoomTest {
    @Test void previewReservesHeadroomForBoostingLitRacksWithoutBrighteningUnlitOnes() {
        float off = SwitchRoom.previewLight(false, LightingControl.MIN);
        assertEquals(off, SwitchRoom.previewLight(false, LightingControl.MAX));
        float low = SwitchRoom.previewLight(true, LightingControl.MIN);
        float medium = SwitchRoom.previewLight(true, 100);
        float high = SwitchRoom.previewLight(true, LightingControl.MAX);
        assertTrue(off < low && low < medium && medium < 1 && high > medium);
    }

    @Test void linkedLightsOutsideTheRoomStayInTheListWithoutFloatingPins() {
        var here = BlockPos.ZERO;
        var links = List.of(here, here.east(), here.east(4));
        var pins = SwitchRoom.mapPins(List.of(here, here.east(), here.north()), links);
        assertEquals(Set.of(here, here.east()), pins);
        assertEquals(3, links.size());
    }

    @Test void aStraightViewOnlyCutsTheWallInFront() {
        assertEquals(SwitchSurvey.SOUTH, SwitchRoom.cameraSides(0));
        assertEquals(SwitchSurvey.NORTH, SwitchRoom.cameraSides((float)Math.PI));
        assertEquals(SwitchSurvey.EAST, SwitchRoom.cameraSides((float)Math.PI/2));
        assertEquals(SwitchSurvey.WEST, SwitchRoom.cameraSides((float)-Math.PI/2));
        assertEquals(SwitchSurvey.EAST | SwitchSurvey.SOUTH, SwitchRoom.cameraSides((float)Math.PI/4));
    }

    @Test void hangingLanternsPutThePinOnTheBurnerAndReachTheChain() {
        var outline = new AABB(.26, 0, .23, .74, 1, .77);
        var owner = new BlockPos(13, 5, -20);
        var lantern = SwitchLantern.form("hanging", true, outline, false, true);
        assertEquals(.5, lantern.bottom() + lantern.height(), 1e-6);
        assertEquals(1.25, lantern.height());
        assertEquals(.27, lantern.radius(), 1e-6);
        assertTrue(lantern.centre(owner).y < owner.getY());
        assertEquals(13.5, lantern.centre(owner).x);
        assertEquals(-19.5, lantern.centre(owner).z);
        assertEquals(60, lantern.quads());
        assertEquals(6, SwitchLantern.form("", true, outline, true, false).quads());
        var small = SwitchLantern.form("wall", false, outline, false, false);
        assertEquals(.75, small.height());
        assertEquals(.5, small.bottom() + small.height()/2, 1e-6);
        assertFalse(small.lit());
    }
}

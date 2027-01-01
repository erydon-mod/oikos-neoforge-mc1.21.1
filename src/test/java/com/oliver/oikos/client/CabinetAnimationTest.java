package com.oliver.oikos.client;

import com.oliver.oikos.Oikos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static com.oliver.oikos.CabinetBlock.*;
import static com.oliver.oikos.client.CabinetRenderer.transition;
import static org.junit.jupiter.api.Assertions.*;

class CabinetAnimationTest {
    @Test
    void decorEditsDoNotStartOrInterruptASwingAndReversalsStayInSync() {
        BookshelfPreviewTest.withAtlas(sprites -> {
            assertEquals(12, Oikos.CABINETS.size());
            for (var cabinet : Oikos.CABINETS) {
                for (Part part : Part.values()) {
                    var closed = cabinet.defaultBlockState().setValue(PART, part);
                    var open = closed.setValue(OPEN, true);
                    var display = open.setValue(DISPLAY, 9);
                    assertFalse(CabinetRenderer.moving(BlockPos.ZERO, closed));
                    assertNull(transition(open, display, null, 0));
                    var swing = transition(closed, open, null, 10);
                    assertNotNull(swing);
                    assertEquals(.5, swing.progress(13, .5f));
                    assertSame(swing, transition(open, display, swing, 13));
                    if (display.hasProperty(INLAY)) {
                        assertSame(swing, transition(display, display.cycle(INLAY), swing, 14));
                        assertNull(transition(display, display.cycle(INLAY), null, 14));
                    }
                    var reverse = transition(display, display.cycle(OPEN), swing, 15);
                    assertEquals(swing.progress(15, 0), reverse.progress(15, 0));
                    assertTrue(reverse.done(20));

                    // Joining a stack, turning the case or replacing it invalidates its old hinges.
                    assertNull(transition(open, open.cycle(PART), swing, 14));
                    assertNull(transition(open, open.cycle(FACING), swing, 14));
                    assertNull(transition(open, Blocks.AIR.defaultBlockState(), swing, 14));
                }
            }
        });
    }
}

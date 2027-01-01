package com.oliver.oikos.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SwitchScreenShortcutTest {
    @Test void creativeJOpensTheTargetWithoutConsultingTheSwitchSurvey() {
        int[] visits = {0};
        boolean handled = SwitchScreen.tryBlockOptions(true, false, () -> {
            visits[0]++;
            return true;
        });
        assertTrue(handled);
        assertEquals(1, visits[0]);
    }

    @Test void shiftJAndSurvivalSkipTheTargetEvenWithAnEditableLightInView() {
        assertFalse(SwitchScreen.tryBlockOptions(true, true, () -> fail("Shift + J must open the designer")));
        for (boolean shift : new boolean[]{false, true}) {
            assertFalse(SwitchScreen.tryBlockOptions(false, shift, () -> fail("Survival must use switch items")));
        }
    }

    @Test void missingOrUnavailableTargetFallsBackToDesigner() {
        assertFalse(SwitchScreen.tryBlockOptions(true, false, () -> false));
    }
}

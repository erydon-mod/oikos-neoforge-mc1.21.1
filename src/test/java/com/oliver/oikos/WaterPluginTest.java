package com.oliver.oikos;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WaterPluginTest {
    @Test
    void theWaterHooksAreExclusiveToTheReviewedStackWithoutDaedalon() {
        String sodium = "0.6.13+mc1.21.1", iris = "1.8.8+mc1.21.1";
        assertTrue(OikosMixinPlugin.supportsIris(iris));
        assertFalse(OikosMixinPlugin.supportsIris(null));
        assertFalse(OikosMixinPlugin.supportsIris("1.7.6+mc1.20.1"));
        assertEquals(List.of("IrisSofaNormalsMixin", "IrisWaterIdsMixin", "IrisWaterVertexMixin", "IrisWaterProgramMixin"),
                OikosMixinPlugin.terrainHooks(sodium, null, iris, false));
        assertEquals(List.of("IrisSofaNormalsMixin"), OikosMixinPlugin.terrainHooks(sodium, null, iris, true));
        assertTrue(OikosMixinPlugin.terrainHooks(sodium, null, null, false).isEmpty());
        assertTrue(OikosMixinPlugin.terrainHooks(null, null, null, false).isEmpty());
        assertTrue(OikosMixinPlugin.terrainHooks(null, null, iris, false).isEmpty());
        assertTrue(OikosMixinPlugin.terrainHooks("0.5.13+mc1.20.1", null, iris, false).isEmpty());
        assertTrue(OikosMixinPlugin.terrainHooks(sodium, "1.0.36+mc1.20.1", iris, false).isEmpty());
        assertTrue(OikosMixinPlugin.terrainHooks(sodium, null, "1.7.6+mc1.20.1", false).isEmpty());
    }
}

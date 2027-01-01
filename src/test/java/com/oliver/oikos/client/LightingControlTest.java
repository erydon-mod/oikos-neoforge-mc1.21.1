package com.oliver.oikos.client;

import com.oliver.oikos.SwitchSurvey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class LightingControlTest {
    @Test
    void roomRadiusSurvivesReopeningAndIsIndependentOfExistingBrightness(@TempDir Path config) throws IOException {
        var brightness = config.resolve("melia-brightness.txt");
        var radius = config.resolve("oikos-room-radius.txt");
        try {
            Files.writeString(brightness, "125");
            LightingControl.load(config);
            assertEquals(6, LightingControl.radius);
            assertEquals(125, PictureLighting.intensity);
            LightingControl.save(config);
            assertFalse(Files.exists(radius));
            assertEquals(18, SwitchSurvey.RADIUS);
            LightingControl.radius = 18;
            LightingControl.save(config);
            assertEquals("18", Files.readString(radius).trim());
            assertEquals("125", Files.readString(brightness));
            LightingControl.radius = 6;
            LightingControl.load(config);
            assertEquals(18, LightingControl.radius);
            for (int r : new int[]{1, 13, 19}) {
                Files.writeString(radius, Integer.toString(r));
                LightingControl.load(config);
                assertEquals(Math.min(18, Math.max(2, r)), LightingControl.radius);
            }
            PictureLighting.intensity = 155;
            LightingControl.save(config);
            LightingControl.load(config);
            assertEquals(155, PictureLighting.intensity);
        } finally {
            LightingControl.load(config.resolve("empty"));
        }
    }
}

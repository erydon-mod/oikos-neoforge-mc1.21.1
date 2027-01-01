package com.oliver.oikos.client;

import com.google.gson.JsonParser;
import com.oliver.oikos.LightFixture;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import org.joml.Vector4f;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/** Four shared atlas sequences, irrespective of the number of visible candles. */
final class CandleFlicker {
    private CandleFlicker() {}

    static int phase(BlockPos pos) {
        return (int) Mth.getSeed(pos) & 3;
    }

    // The radial branch has no aperture or diffuser, so its four existing
    // optics channels can carry the share of wicks using each animation.
    static void weights(Vector4f optics, LightFixture fixture, boolean large, boolean grand, BlockPos pos) {
        if (fixture == LightFixture.GOTHIC_PENDANT) {
            optics.set(.25f); // Both wheels use all four phases equally.
            return;
        }
        int count = grand ? 7 : large ? 3 : fixture == LightFixture.GOTHIC_DESK ? 1 : 2;
        int start = phase(pos);
        optics.zero();
        // Each successive taper uses the next atlas animation, wrapping after four.
        for (int i = 0; i < count; i++) {
            int channel = (start + i) & 3;
            optics.setComponent(channel, optics.get(channel) + 1f / count);
        }
    }

    // Read the bundled frame lengths once, only when Iris needs them.
    // No per-fitting tick, relighting, extra texture sample or grid upload.
    private static final class Timings {
        static final float[][] TRACKS = {track(""), track("1"), track("2"), track("3")};

        static float[] track(String suffix) {
            String file = "/assets/oikos/textures/block/lights/flame" + suffix + ".png.mcmeta";
            try (var stream = CandleFlicker.class.getResourceAsStream(file)) {
                if (stream == null) return new float[1];
                var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
                var animation = AnimationMetadataSection.SERIALIZER.fromJson(json.getAsJsonObject().getAsJsonObject("animation"));
                var frames = new ArrayList<Float>();
                animation.forEachFrame((pose, ticks) -> {
                    float change = switch (pose) { case 0 -> .03f; case 1 -> -.095f; default -> -.035f; };
                    for (int i = 0; i < ticks; i++) frames.add(change);
                });
                float[] track = new float[Math.max(1, frames.size())];
                for (int i = 0; i < frames.size(); i++) track[i] = frames.get(i);
                return track;
            } catch (IOException | RuntimeException unavailable) {
                return new float[1];
            }
        }
    }

    static Vector4f at(long tick) {
        var change = new Vector4f();
        for (int i = 0; i < 4; i++) {
            var sequence = Timings.TRACKS[i];
            change.setComponent(i, sequence[Math.floorMod(tick, sequence.length)]);
        }
        return change;
    }
}

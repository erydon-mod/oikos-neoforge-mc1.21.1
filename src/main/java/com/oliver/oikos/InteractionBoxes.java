package com.oliver.oikos;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/** Offline fits for expensive sections only. The authored banks also drive
 * lighting, material selection and hinges, and must remain unchanged. */
final class InteractionBoxes {
    private static final Map<String, double[][]> FITS = load();

    private InteractionBoxes() {}

    static double[][] section(String design, int section, double[][] original) {
        return FITS.getOrDefault(design + "/" + section, original);
    }

    static double[][] stair(String key) {
        var boxes = FITS.get("spiral/" + key);
        if (boxes == null) throw new IllegalStateException("Missing stair fit " + key);
        return boxes;
    }

    private static Map<String, double[][]> load() {
        String path = "/oikos_interaction_boxes.json.gz";
        try (var stream = InteractionBoxes.class.getResourceAsStream(path)) {
            if (stream == null) throw new IOException("Missing " + path);
            try (var reader = new InputStreamReader(new GZIPInputStream(stream), StandardCharsets.UTF_8)) {
                var type = new TypeToken<Map<String, double[][]>>() {}.getType();
                return new Gson().fromJson(reader, type);
            }
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }
}

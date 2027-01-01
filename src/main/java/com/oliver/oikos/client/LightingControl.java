package com.oliver.oikos.client;

import com.oliver.oikos.SwitchSurvey;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Client preferences. The switch item carries no shader or machine-specific settings. */
final class LightingControl {
    static final int MIN = 25, MAX = 250;
    private static int savedBrightness = 100, savedRadius = 6;
    static int radius = savedRadius;

    static int fromTrack(double t) {
        return Math.max(MIN, Math.min(MAX, MIN + 5 * (int) Math.round(Math.max(0, Math.min(1, t)) * 45)));
    }

    static void load() {
        load(FabricLoader.getInstance().getConfigDir());
    }

    static void load(Path config) {
        var brightness = config.resolve("oikos-brightness.txt");
        if (!Files.isRegularFile(brightness)) brightness = config.resolve("melia-brightness.txt");
        PictureLighting.intensity = savedBrightness = read(brightness, 100, MIN, MAX);
        radius = savedRadius = read(config.resolve("oikos-room-radius.txt"), 6, 2, SwitchSurvey.RADIUS);
    }

    private static int read(Path path, int fallback, int min, int max) {
        try {
            if (!Files.isRegularFile(path)) return fallback;
            int value = Integer.parseInt(Files.readString(path).trim());
            return Math.max(min, Math.min(max, value));
        } catch (IOException | NumberFormatException err) {
            LoggerFactory.getLogger("oikos").warn("Could not read {}", path, err);
            return fallback;
        }
    }

    static void save() {
        save(FabricLoader.getInstance().getConfigDir());
    }

    static void save(Path config) {
        savedBrightness = write(config.resolve("oikos-brightness.txt"), savedBrightness, PictureLighting.intensity);
        savedRadius = write(config.resolve("oikos-room-radius.txt"), savedRadius, radius);
    }

    private static int write(Path path, int saved, int value) {
        if (saved == value) return saved;
        try {
            Files.writeString(path, value + "\n");
            return value;
        } catch (IOException err) {
            LoggerFactory.getLogger("oikos").warn("Could not save {}", path, err);
            return saved;
        }
    }
}

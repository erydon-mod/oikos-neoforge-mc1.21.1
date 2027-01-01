package com.oliver.oikos.client;

import com.google.gson.Gson;
import com.oliver.oikos.SpiralStairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

/** Light can pass over each tread and under the landing. All woods share these eight shapes. */
final class SpiralShadows {
    private record Parts(double[][] collision, double[][] top) {}
    private static final List<List<AABB>> SHAPES = load();

    private SpiralShadows() {}

    static List<AABB> boxes(BlockState state) {
        int turns = (state.getValue(SpiralStairBlock.FACING).get2DDataValue() - Direction.WEST.get2DDataValue()) & 3;
        return SHAPES.get(2 * turns + (state.getValue(SpiralStairBlock.CAP) ? 1 : 0));
    }

    // Read the original plates before voxelisation splits them at every
    // crossing of the shaft, the four tread heights and the landing.
    private static List<List<AABB>> load() {
        String path = "/assets/oikos/spiral/shapes.json.gz";
        try (var stream = SpiralShadows.class.getResourceAsStream(path)) {
            if (stream == null) throw new IOException("Missing " + path);
            try (var reader = new InputStreamReader(new GZIPInputStream(stream), StandardCharsets.UTF_8)) {
                var parts = new Gson().fromJson(reader, Parts.class);
                var shapes = new ArrayList<List<AABB>>(8);
                for (int turns = 0; turns < 4; turns++) {
                    var flight = new ArrayList<AABB>(parts.collision.length + parts.top.length);
                    for (var plate : parts.collision) flight.add(rotate(plate, turns, false));
                    shapes.add(List.copyOf(flight));
                    for (var plate : parts.top) flight.add(rotate(plate, turns, true));
                    shapes.add(List.copyOf(flight));
                }
                return List.copyOf(shapes);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static AABB rotate(double[] plate, int turns, boolean landing) {
        double x0 = plate[0], z0 = plate[2], x1 = plate[3], z1 = plate[5];
        // The source is west-facing, in sixteenths about the pivot centre.
        for (int i = 0; i < turns; i++) {
            double nextX0 = 16 - z1, nextX1 = 16 - z0;
            z0 = x0;
            z1 = x1;
            x0 = nextX0;
            x1 = nextX1;
        }
        // The walking surface is only 1/32 thick. The visible timber fills
        // the top quarter of the block. Keep both faces inside that timber
        // by one packed shadow unit so the underside can receive light too.
        double bottom = landing ? .75 + 1.0 / 256 : plate[1] / 16;
        double top = landing ? 1 - 1.0 / 256 : plate[4] / 16;
        return new AABB(x0 / 16, bottom, z0 / 16, x1 / 16, top, z1 / 16);
    }
}

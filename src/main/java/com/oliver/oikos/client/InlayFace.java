package com.oliver.oikos.client;

import com.oliver.oikos.client.PolishedGeometry.Face;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A single fitted surface. The native border has a binary mask with stepped
 * mitres. Partition it once, then clip to each exposed wall or soffit in UV
 * space. Each square of wood belongs to either the field or the border.
 */
final class InlayFace {
    private static final int SIZE = 128;
    private record Rect(int x, int y, int endX, int endY, boolean trim) {}
    private record Run(int x, int endX, boolean trim) {}
    private static final List<List<Rect>> TILES = partitions();

    // Same 128 px construction as tools/parquet/inlay.py, including the
    // 40 px rail and the 7 one-pixel steps where two outside rails meet.
    static boolean trim(int mask, int x, int y) {
        boolean left = x < SIZE/2, top = y < SIZE/2;
        int u = left ? x : SIZE-1-x, v = top ? y : SIZE-1-y;
        boolean across = (mask & (left ? 1 : 16)) != 0;
        boolean along = (mask & (top ? 64 : 4)) != 0;
        if (across && along) {
            int diagonal = top ? (left ? 128 : 32) : (left ? 2 : 8);
            return (mask & diagonal) == 0 && u < 40 && v < 40;
        }
        if (across) return v < 40;
        if (along) return u < 40;
        return u < 40 || v < 40 || u + v < 87;
    }

    private static List<List<Rect>> partitions() {
        var tiles = new ArrayList<List<Rect>>(FloorInlay.TILES);
        for (int tile = 0; tile < FloorInlay.TILES; tile++) {
            int mask = Synapheia.connectedMask(tile);
            var rects = new ArrayList<Rect>();
            var last = new HashMap<Run,Integer>();
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE;) {
                    boolean trim = trim(mask, x, y);
                    int end = x + 1;
                    while (end < SIZE && trim(mask, end, y) == trim) end++;
                    var run = new Run(x, end, trim);
                    Integer index = last.get(run);
                    if (index != null && rects.get(index).endY == y) {
                        rects.set(index, new Rect(x, rects.get(index).y, end, y+1, trim));
                    } else {
                        last.put(run, rects.size());
                        rects.add(new Rect(x, y, end, y+1, trim));
                    }
                    x = end;
                }
            }
            tiles.add(List.copyOf(rects));
        }
        return List.copyOf(tiles);
    }

    private final Direction side;
    private final float plane;
    private final int left, top, right, bottom;
    private final TextureAtlasSprite[] tiles;
    private final Map<Integer, Fit> cuts = new ConcurrentHashMap<>();

    InlayFace(Face face, TextureAtlasSprite[] tiles) {
        side = face.side();
        this.tiles = tiles;
        plane = switch (side.getAxis()) {
            case X -> face.a().x();
            case Y -> face.a().y();
            case Z -> face.a().z();
        };
        float u = Synapheia.u(side, face.a().x(), face.a().z());
        float v = Synapheia.v(side, face.a().y(), face.a().z());
        float u1 = Synapheia.u(side, face.c().x(), face.c().z());
        float v1 = Synapheia.v(side, face.c().y(), face.c().z());
        left = Math.round(Math.min(u, u1) * SIZE);
        top = Math.round(Math.min(v, v1) * SIZE);
        right = Math.round(Math.max(u, u1) * SIZE);
        bottom = Math.round(Math.max(v, v1) * SIZE);
    }

    List<BakedQuad> parts(int tile, TextureAtlasSprite grain) {
        return cuts.computeIfAbsent(tile, Fit::new).parts(grain);
    }

    // Per atlas and clipped face. The strips are independent of the 6x6
    // repeating wood phase. Only materialise phases actually used in a scene.
    private final class Fit {
        private final List<BakedQuad> strips = new ArrayList<>();
        private final List<Rect> fields = new ArrayList<>();
        private final Map<TextureAtlasSprite, List<BakedQuad>> phases = new ConcurrentHashMap<>();

        Fit(int tile) {
            for (Rect rect : TILES.get(tile)) {
                int x = Math.max(left, rect.x), y = Math.max(top, rect.y);
                int x1 = Math.min(right, rect.endX), y1 = Math.min(bottom, rect.endY);
                if (x >= x1 || y >= y1) continue;
                var cut = new Rect(x, y, x1, y1, rect.trim);
                if (rect.trim) strips.add(quad(tiles[tile], cut));
                else fields.add(cut);
            }
        }

        List<BakedQuad> parts(TextureAtlasSprite grain) {
            if (fields.isEmpty()) return strips;
            return phases.computeIfAbsent(grain, sprite -> {
                var result = new ArrayList<BakedQuad>(fields.size() + strips.size());
                for (Rect field : fields) result.add(quad(sprite, field));
                result.addAll(strips);
                return List.copyOf(result);
            });
        }
    }

    private BakedQuad quad(TextureAtlasSprite sprite, Rect rect) {
        int[] data = new int[32];
        int normal = (side.getStepX()*127 & 255) | ((side.getStepY()*127 & 255) << 8)
                | ((side.getStepZ()*127 & 255) << 16);
        for (int i = 0; i < 4; i++) {
            int j = 8*i;
            float u = (float)(i < 2 ? rect.x : rect.endX) / SIZE;
            float v = (float)(i == 0 || i == 3 ? rect.y : rect.endY) / SIZE;
            float x = switch (side) {
                case WEST, EAST -> plane;
                case NORTH -> 1-u;
                default -> u;
            };
            float y = side == Direction.DOWN ? plane : 1-v;
            float z = switch (side) {
                case DOWN -> 1-v;
                case WEST -> u;
                case EAST -> 1-u;
                default -> plane;
            };
            data[j] = Float.floatToRawIntBits(x);
            data[j+1] = Float.floatToRawIntBits(y);
            data[j+2] = Float.floatToRawIntBits(z);
            data[j+3] = -1;
            data[j+4] = Float.floatToRawIntBits(sprite.getU(u));
            data[j+5] = Float.floatToRawIntBits(sprite.getV(v));
            data[j+7] = normal;
        }
        return new BakedQuad(data, -1, side, sprite, true);
    }
}

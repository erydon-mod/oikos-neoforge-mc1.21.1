package com.oliver.oikos.client;

import com.oliver.oikos.MirrorBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;

import java.nio.ByteBuffer;
import java.util.List;

/** Build the room from baked, atlas-mapped faces. No entity, fluid, particle or recursive mirror pass. */
final class MirrorMesh {
    static final int STRIDE = 28, LIMIT = 65536;
    private static final Direction[] FACES = Direction.values();
    private final Minecraft client = Minecraft.getInstance();
    private final SodiumTerrain.Scratch scratch = new SodiumTerrain.Scratch();
    private final java.util.Set<Class<?>> unsupported = new java.util.HashSet<>();
    private final RandomSource random = RandomSource.create();
    private final ClientLevel world;
    private final ByteBuffer vertices;
    private final Vec3 centre;
    private int details;
    boolean candles;
    private final byte[] light = new byte[6];

    MirrorMesh(ClientLevel world, ByteBuffer vertices, Vec3 centre) {
        this.world = world;
        this.vertices = vertices;
        this.centre = centre;
    }

    void collect(BlockPos anchor, Direction front) {
        // Visit closest first. A very dense build hits the triangle budget, never an unbounded VBO.
        for (var p : BlockPos.withinManhattan(anchor, 10, 6, 10)) {
            if (!vertices.hasRemaining()) return;
            int depth = (p.getX() - anchor.getX()) * front.getStepX()
                    + (p.getZ() - anchor.getZ()) * front.getStepZ();
            if (depth < 0 || !world.hasChunkAt(p)) continue;
            var state = world.getBlockState(p);
            if (state.getRenderShape() != RenderShape.MODEL || state.getBlock() instanceof MirrorBlock) continue;
            var model = client.getBlockRenderer().getBlockModel(state);
            if (unsupported.contains(model.getClass())) continue;
            boolean solid = state.isSolidRender(world, p);
            int hidden = 0;
            for (var side : FACES) {
                var next = p.relative(side);
                if (world.hasChunkAt(next) && world.getBlockState(next).isSolidRender(world, next)) hidden |= 1 << side.get3DDataValue();
            }
            if (hidden == 63) continue;
            int sky = solid ? 0 : world.getBrightness(LightLayer.SKY, p);
            int block = solid ? 0 : world.getBrightness(LightLayer.BLOCK, p);
            for (var side : FACES) {
                var next = p.relative(side);
                if (!world.hasChunkAt(next)) {
                    light[side.get3DDataValue()] = (byte) (sky * 16 + block);
                    continue;
                }
                light[side.get3DDataValue()] = (byte) (Math.max(sky, world.getBrightness(LightLayer.SKY, next)) * 16
                        + Math.max(block, world.getBrightness(LightLayer.BLOCK, next)));
            }
            int mask = hidden;
            Runnable emit = () -> {
                long seed = state.getSeed(p);
                random.setSeed(seed);
                append(p, state, model.getQuads(state, null, random));
                for (var side : FACES) {
                    if (!vertices.hasRemaining()) return;
                    if ((mask & 1 << side.get3DDataValue()) != 0) continue;
                    random.setSeed(seed);
                    append(p, state, model.getQuads(state, side, random));
                }
            };
            // A third-party model may only support a renderer-specific context.
            // Discard that model's partial output without losing the rest of the room.
            int start = vertices.position();
            int detailStart = details;
            try {
                if (SodiumTerrain.furniture(model)) new SodiumTerrain(world, p, scratch).preview(emit);
                else emit.run();
            } catch (UnsupportedOperationException | IllegalStateException invalid) {
                vertices.position(start);
                details = detailStart;
                unsupported.add(model.getClass());
                org.slf4j.LoggerFactory.getLogger(MirrorMesh.class).debug("Skipping unsupported mirror model {}", state, invalid);
            }
        }
    }

    // Reserve space for the structure of the room. A carved panel can otherwise consume
    // the entire budget in sub-pixel mouldings before we ever get to the opposite wall.
    static float twiceArea(int[] a, int s) {
        float dx = Float.intBitsToFloat(a[2*s]) - Float.intBitsToFloat(a[0]);
        float dy = Float.intBitsToFloat(a[2*s+1]) - Float.intBitsToFloat(a[1]);
        float dz = Float.intBitsToFloat(a[2*s+2]) - Float.intBitsToFloat(a[2]);
        float ex = Float.intBitsToFloat(a[3*s]) - Float.intBitsToFloat(a[s]);
        float ey = Float.intBitsToFloat(a[3*s+1]) - Float.intBitsToFloat(a[s+1]);
        float ez = Float.intBitsToFloat(a[3*s+2]) - Float.intBitsToFloat(a[s+2]);
        return Math.max(Math.abs(dx * ey - dy * ex),
                Math.max(Math.abs(dy * ez - dz * ey), Math.abs(dz * ex - dx * ez)));
    }

    private void append(BlockPos pos, BlockState state, List<BakedQuad> faces) {
        float x = (float) (pos.getX() - centre.x);
        float y = (float) (pos.getY() - centre.y);
        float z = (float) (pos.getZ() - centre.z);
        for (var face : faces) {
            if (!vertices.hasRemaining()) return;
            int[] data = face.getVertices();
            int stride = data.length / 4;
            if (stride < 6) continue;
            int tint = face.isTinted() ? client.getBlockColors().getColor(state, world, pos, face.getTintIndex()) : -1;
            var normal = face.getDirection();
            var sprite = face.getSprite().contents().name().getPath();
            boolean flame = sprite.startsWith("block/lights/flame") || sprite.startsWith("block/lights/heart");
            candles |= flame;
            boolean glow = sprite.endsWith("_lit") || flame;
            float area = twiceArea(data, stride);
            if (!glow && area < .025f) {
                if (area < .00045f || details >= LIMIT * 2 / 3) continue;
                details++;
            }
            for (int i = 0; i < 4; i++) {
                int j = i * stride;
                vertices.putFloat(x + Float.intBitsToFloat(data[j]))
                        .putFloat(y + Float.intBitsToFloat(data[j + 1]))
                        .putFloat(z + Float.intBitsToFloat(data[j + 2]))
                        .putFloat(Float.intBitsToFloat(data[j + 4]))
                        .putFloat(Float.intBitsToFloat(data[j + 5]))
                        .put((byte) (tint >> 16)).put((byte) (tint >> 8)).put((byte) tint)
                        .put((byte) (glow ? 255 : 0))
                        .put((byte) normal.getStepX()).put((byte) normal.getStepY())
                        .put((byte) normal.getStepZ()).put(light[normal.get3DDataValue()]);
            }
        }
    }
}

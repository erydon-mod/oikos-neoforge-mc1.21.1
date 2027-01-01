package com.oliver.oikos.client;

import com.oliver.oikos.MirrorBlock;
import com.oliver.oikos.PanellingBlock;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashSet;
import java.util.Set;
import java.util.function.IntSupplier;

/**
 * One planar reflection per view, shared by all tiles on that plane. Index only chunks
 * containing mirrors. The refresh runs outside the terrain program, never in a recursive
 * world render. If Iris stops requesting the sampler, the work stops too.
 */
public final class MirrorScene {
    private static final Logger LOG = LoggerFactory.getLogger(MirrorScene.class);
    private static final String ROOM = "oikosMirrorRoom";
    private static final Long2ObjectOpenHashMap<Set<BlockPos>> CHUNKS = new Long2ObjectOpenHashMap<>();
    private static final Vector4f OFF = new Vector4f();
    private static ClientLevel owner;
    private static MirrorSurface surface;
    private static Vector4f plane = OFF;
    private static BlockPos anchor;
    private static Object atlas;
    private static int active, cooldown, lightDelay;
    private static boolean dirty, failed;

    private MirrorScene() {}

    public static void addSampler(Object holder) {
        try {
            var api = Class.forName("net.irisshaders.iris.gl.sampler.SamplerHolder");
            if (!(boolean) api.getMethod("hasSampler", String.class).invoke(holder, ROOM)) return;
            failed = false; // Allow recovery when the shader pack is reloaded.
            var add = api.getMethod("addDynamicSampler", IntSupplier.class, String[].class);
            IntSupplier id = () -> {
                active = 2;
                return surface == null ? 0 : surface.texture;
            };
            if (!(boolean) add.invoke(holder, id, new String[]{ROOM})) {
                LOG.warn("[oikos] No available unit for the local mirror texture");
            }
        } catch (ReflectiveOperationException e) {
            LOG.warn("[oikos] Iris mirror sampler unavailable", e);
        }
    }

    static Vector4f plane() { return plane; }

    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (cooldown > 0) cooldown--;
            // Vanilla torch and skylight propagation can trail the geometry update.
            if (lightDelay > 0 && --lightDelay == 0) dirty = true;
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> release());
        WorldRenderEvents.AFTER_SETUP.register(MirrorScene::render);
    }

    private static void release() {
        if (surface != null) surface.close();
        surface = null;
        anchor = null;
        cooldown = lightDelay = 0;
        atlas = null;
        plane = OFF;
    }

    static void use(ClientLevel world) {
        if (owner == world) return;
        release();
        failed = false;
        CHUNKS.clear();
        owner = world;
    }

    static void unload(ChunkPos chunk) {
        CHUNKS.remove(chunk.toLong());
        if (anchor != null && Math.abs((anchor.getX() >> 4) - chunk.x) <= 1
                && Math.abs((anchor.getZ() >> 4) - chunk.z) <= 1) dirty = true;
    }

    static void add(BlockPos pos) {
        CHUNKS.computeIfAbsent(ChunkPos.asLong(pos), key -> new HashSet<>()).add(pos.immutable());
    }

    static void changed(ClientLevel world, BlockPos pos, BlockState before, BlockState after) {
        if (before == after) return;
        if (after.getBlock() instanceof MirrorBlock) {
            use(world);
            add(pos);
        } else if (owner != world) {
            return;
        } else if (before.getBlock() instanceof MirrorBlock) {
            long key = ChunkPos.asLong(pos);
            var tiles = CHUNKS.get(key);
            if (tiles != null && tiles.remove(pos) && tiles.isEmpty()) CHUNKS.remove(key);
        }
        if (anchor == null || Math.abs(anchor.getX() - pos.getX()) > 11
                || Math.abs(anchor.getZ() - pos.getZ()) > 11 || Math.abs(anchor.getY() - pos.getY()) > 7) return;
        dirty = true;
        if (before.getLightEmission() != after.getLightEmission()) lightDelay = 5;
    }

    // Same plane as tools/bedroom/generate.cjs, 2/64 in front of the panel surface.
    static Vec3 centre(BlockPos pos, Direction front, int inset) {
        return Vec3.atCenterOf(pos).relative(front, 2 / 64.0 - .5 - inset / 8.0);
    }

    private static void render(WorldRenderContext context) {
        plane = OFF;
        if (failed || owner != context.world()) return;
        if (active <= 0 || CHUNKS.isEmpty()) {
            if (active > 0) active--;
            if (surface != null) release();
            return;
        }
        active--;
        try {
            var eye = context.camera().getPosition();
            var pos = BlockPos.containing(eye);
            BlockPos nearest = null;
            Direction front = null;
            Vec3 centre = null;
            double best = 12 * 12;
            int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
            for (int x = cx - 1; x <= cx + 1; x++) for (int z = cz - 1; z <= cz + 1; z++) {
                var tiles = CHUNKS.get(ChunkPos.asLong(x, z));
                if (tiles == null) continue;
                for (var tile : tiles) {
                    if (tile.distSqr(pos) > 15 * 15 || !owner.hasChunkAt(tile)) continue;
                    var state = owner.getBlockState(tile);
                    if (!(state.getBlock() instanceof MirrorBlock)) continue;
                    var face = state.getValue(MirrorBlock.FACING);
                    if (!owner.hasChunkAt(tile.relative(face.getOpposite()))) continue;
                    var point = centre(tile, face, PanellingBlock.insetEighths(owner, tile, face));
                    if (eye.subtract(point).dot(Vec3.atLowerCornerOf(face.getNormal())) <= .035) continue;
                    double distance = point.distanceToSqr(eye);
                    if (distance >= best || (context.frustum() != null
                            && !context.frustum().isVisible(AABB.ofSize(point, 1, 1, 1)))) continue;
                    best = distance;
                    nearest = tile;
                    centre = point;
                    front = face;
                }
            }
            if (nearest == null) return;
            var models = Minecraft.getInstance().getModelManager().getMissingModel();
            if (surface == null) surface = new MirrorSurface();
            // Keep the mesh stable as the closest tile changes on a multi-panel mirror.
            // Bound the build rate even between two perpendicular plates. Never
            // display the previous plane on a different mirror while waiting.
            boolean covered = surface.covers(centre, front);
            if (atlas == models && !covered && cooldown > 0) return;
            if ((dirty && cooldown == 0) || atlas != models || !covered) {
                anchor = nearest;
                atlas = models;
                surface.bake(owner, anchor, centre, front);
                cooldown = 4;
                dirty = false;
            }
            plane = surface.render(owner, eye);
        } catch (RuntimeException e) {
            failed = true;
            release();
            LOG.warn("[oikos] Local reflection unavailable, keeping the native mirror material", e);
        }
    }
}

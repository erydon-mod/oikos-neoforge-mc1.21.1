package com.oliver.oikos.client;

import com.oliver.oikos.BedroomFurniture;
import com.oliver.oikos.BathroomBlock;
import com.oliver.oikos.BlindBlock;
import com.oliver.oikos.BookshelfBlock;
import com.oliver.oikos.BookshelfDoorBlock;
import com.oliver.oikos.CabinetBlock;
import com.oliver.oikos.CofferedCeilingBlock;
import com.oliver.oikos.CorniceBlock;
import com.oliver.oikos.CeilingLightBlock;
import com.oliver.oikos.FourPosterBedBlock;
import com.oliver.oikos.LightFixture;
import com.oliver.oikos.MirrorBlock;
import com.oliver.oikos.JoineryBlock;
import com.oliver.oikos.OikosMixinPlugin;
import com.oliver.oikos.PanelDoorBlock;
import com.oliver.oikos.PanellingBlock;
import com.oliver.oikos.WindowBlock;
import com.oliver.oikos.PictureLightBlock;
import com.oliver.oikos.SofaBlock;
import com.oliver.oikos.SpiralStairBlock;
import com.oliver.oikos.SpotlightMount;
import com.oliver.oikos.WineRackBlock;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.BlockGetter;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;

/** Client thread only. Discover sources via chunk palettes and edits, never by scanning around the camera. */
public final class PictureLighting {
    private static final Logger LOG = LoggerFactory.getLogger(PictureLighting.class);
    /** Per-client shader output in percent. Changing it never rebuilds the light grid. */
    public static int intensity = 100;

    // A visible surface can be lit from beyond the shader's 32-block draw
    // distance. Allow for the three-block camera drift between grid updates,
    // diagonal beam edges and emitters mounted outside their owner's cell.
    private static final int RECEIVER_RANGE = 32 + 3;
    private static final int RANGE = RECEIVER_RANGE + LightFixture.REACH + 3;
    private static final int EDIT_RADIUS = LightFixture.REACH + 1;
    private static final int UPDATE_RANGE = RANGE + EDIT_RADIUS + 2;
    private static final Long2ObjectOpenHashMap<Set<BlockPos>> CHUNKS = new Long2ObjectOpenHashMap<>();
    private static final List<Lamp> ACTIVE = new ArrayList<>();
    private static final Map<BlockPos, Lamp> CACHE = new HashMap<>();
    private static final LightGrid GRID = new LightGrid();
    private static final Vector4f OFF = new Vector4f();
    private static ClientLevel owner;
    private static BlockPos centre;
    private static boolean dirty;
    private static boolean hasCandles;
    private static volatile long animationTick;
    private static Vector4f flicker = OFF;

    private PictureLighting() {}

    static void register() {
        if (!OikosMixinPlugin.supportsPictureLights()) return;
        MirrorScene.register();
        ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> {
            use(world);
            remove(chunk.getPos());
            // The two indices share the same palette scan. A mirror is never a light.
            chunk.findBlocks(state -> lit(state) || state.getBlock() instanceof MirrorBlock,
                    (pos, state) -> {
                        if (state.getBlock() instanceof MirrorBlock) MirrorScene.add(pos);
                        else add(pos);
                    });
        });
        ClientChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> {
            if (owner == world) remove(chunk.getPos());
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> use(client.level));
        // Vanilla ticks the texture atlas while a world exists, even in the pause menu.
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            if (client.level != null) {
                animationTick++;
                if (hasCandles) flicker = CandleFlicker.at(animationTick);
            }
        });
    }

    static void atlasReloaded() {
        animationTick = 0;
    }

    static Vector4f flicker() {
        return flicker;
    }

    private static void use(ClientLevel world) {
        if (owner == world) return;
        MirrorScene.use(world);
        CHUNKS.clear();
        CACHE.clear();
        ACTIVE.clear();
        hasCandles = false;
        centre = null;
        owner = world;
        dirty = false;
    }

    static boolean lit(BlockState state) {
        if (state.getBlock() instanceof WineRackBlock) return state.getValue(WineRackBlock.LIT);
        if (!(state.getBlock() instanceof PictureLightBlock) || !state.getValue(PictureLightBlock.LIT)) return false;
        if (!state.hasProperty(CeilingLightBlock.PART)) return true;
        return switch (state.getValue(CeilingLightBlock.PART)) {
            case SINGLE, BOTTOM -> true;
            case TOP, ROD -> false;
        };
    }

    private static void add(BlockPos pos) {
        CHUNKS.computeIfAbsent(ChunkPos.asLong(pos), key -> new HashSet<>()).add(pos.immutable());
        if (near(pos)) dirty = true;
    }

    private static boolean near(BlockPos pos) {
        return centre == null || centre.distSqr(pos) <= RANGE * RANGE;
    }

    private static void remove(ChunkPos chunk) {
        MirrorScene.unload(chunk);
        CHUNKS.remove(chunk.toLong());
        // Invalidate nearby cached blockers too, including panels in an adjacent chunk.
        if (CACHE.keySet().removeIf(p -> p.getX() >= chunk.getMinBlockX() - EDIT_RADIUS && p.getX() <= chunk.getMaxBlockX() + EDIT_RADIUS
                && p.getZ() >= chunk.getMinBlockZ() - EDIT_RADIUS && p.getZ() <= chunk.getMaxBlockZ() + EDIT_RADIUS)) dirty = true;
    }

    public static void changed(ClientLevel world, BlockPos pos, BlockState before, BlockState after) {
        if (before == after) return;
        MirrorScene.changed(world, pos, before, after);
        // A coffer or layer may change depth while keeping its JSON model.
        // Include unlit spotlights and owners below a chunk section boundary.
        if (before.is(after.getBlock()) && (after.hasProperty(BlockStateProperties.LAYERS)
                || after.getBlock().getStateDefinition().getProperty("unused") != null)) {
            boolean coffer = after.getBlock() instanceof CofferedCeilingBlock;
            if (coffer || after.getBlock() instanceof JoineryBlock) {
                Minecraft.getInstance().levelRenderer.setSectionDirty(
                        pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
            }
            var below = pos.below();
            if (world.hasChunkAt(below) && world.getBlockState(below).getBlock() instanceof PictureLightBlock lamp
                    && (coffer && lamp.fixture().mount == LightFixture.Mount.CEILING ||
                        lamp.fixture().spotlight() && SpotlightMount.rise(before) != SpotlightMount.rise(after))) {
                Minecraft.getInstance().levelRenderer.setSectionDirty(
                        below.getX() >> 4, below.getY() >> 4, below.getZ() >> 4);
            }
        }
        // Vanilla groups states with one JSON fallback. A half-step or
        // resize changes the baked mesh even if that fallback is identical.
        if (before.getBlock() instanceof PictureLightBlock && after.is(before.getBlock())
                && PictureLightBlock.facing(before) == PictureLightBlock.facing(after)
                && before.getValue(PictureLightBlock.LIT) == after.getValue(PictureLightBlock.LIT)) {
            world.sendBlockUpdated(pos, before, after, Block.UPDATE_CLIENTS);
        }
        // The glass never changes the collision volume. Toggling a whole
        // run must not invalidate the same nearby shadow records per shelf.
        boolean sameCase = before.getBlock() instanceof WineRackBlock && after.is(before.getBlock())
                && before.getValue(WineRackBlock.FACING) == after.getValue(WineRackBlock.FACING);
        if (sameCase && before.getValue(WineRackBlock.LIT) == after.getValue(WineRackBlock.LIT)) return;
        if (lit(after)) {
            use(world);
            add(pos);
        } else if (world != owner || CHUNKS.isEmpty()) {
            return;
        } else if (lit(before)) {
            long key = ChunkPos.asLong(pos);
            var lamps = CHUNKS.get(key);
            if (lamps != null && lamps.remove(pos) && lamps.isEmpty()) CHUNKS.remove(key);
            if (near(pos)) dirty = true;
        }
        if (sameCase) {
            CACHE.remove(pos);
            return;
        }
        if (CACHE.isEmpty() || centre == null || centre.distSqr(pos) > UPDATE_RANGE * UPDATE_RANGE) return;
        boolean bathroom = before.getBlock() instanceof BathroomBlock || after.getBlock() instanceof BathroomBlock;
        boolean overhang = bathroom || overhangs(before) || overhangs(after);
        // A changed end can turn a pair into a three-seat run. Check both
        // axes on rotation, without invalidating the diagonal corners.
        AABB oldRun = SofaShadows.affected(pos, before);
        AABB newRun = SofaShadows.affected(pos, after);
        // Visit the neighbouring source chunks only. A chain has no emitters to invalidate.
        for (int x = (pos.getX() - EDIT_RADIUS) >> 4; x <= (pos.getX() + EDIT_RADIUS) >> 4; x++) {
            for (int z = (pos.getZ() - EDIT_RADIUS) >> 4; z <= (pos.getZ() + EDIT_RADIUS) >> 4; z++) {
                var nearby = CHUNKS.get(ChunkPos.asLong(x, z));
                if (nearby == null) continue;
                for (var p : nearby) {
                    if (Math.abs(p.getX() - pos.getX()) > EDIT_RADIUS || Math.abs(p.getZ() - pos.getZ()) > EDIT_RADIUS
                            || Math.abs(p.getY() - pos.getY()) > EDIT_RADIUS) continue;
                    var lamp = CACHE.get(p);
                    if (lamp != null && (lamp.affectedBy(pos, oldRun, newRun) || overhang && lamp.bounds.intersects(
                            new AABB(pos).inflate(1, 0, 1).expandTowards(0, bathroom ? .5 : 0, 0)))) {
                        CACHE.remove(p);
                        dirty = true;
                    }
                }
            }
        }
        if (!lit(after)) CACHE.remove(pos);
    }

    // The first four boxes fit inline. Crowded rooms append groups of four
    // to the same record, so a fifth nearby obstacle cannot erase a wall.
    private static final float[] EMPTY = new float[0];
    record Shadows(Matrix4f data, float[] extra, AABB receivers) {}
    record Lamp(BlockPos pos, Vec3 origin, Matrix4f data, Vector4f cone, AABB bounds, Vector4f optics, float[] extra,
                ShadowIndex index) {
        Lamp(BlockPos pos, Vec3 origin, Matrix4f data, Vector4f cone, AABB bounds, Vector4f optics, float[] extra) {
            this(pos, origin, data, cone, bounds, optics, extra, ShadowIndex.build(data, cone, optics, extra));
        }
        // A negative facing tag is a self-contained wine strip, with no shadow records.
        boolean strip() { return data.m03() < 0; }
        float[] tail() { return index == null ? extra : index.table(); }
        int texels() { return strip() ? 1 : 6 + tail().length / 4; }

        boolean affectedBy(BlockPos edit, AABB oldRun, AABB newRun) {
            return affectedBy(edit) || !strip() && (oldRun != null && bounds.intersects(oldRun)
                    || newRun != null && bounds.intersects(newRun));
        }

        boolean affectedBy(BlockPos edit) {
            if (strip()) return pos.equals(edit);
            // Nearby mounting and door changes can shift the aperture or
            // expose more of a wall. Farther away, only consider lit cells.
            int x = edit.getX(), y = edit.getY(), z = edit.getZ();
            if (Math.abs(x - pos.getX()) <= 4 && Math.abs(z - pos.getZ()) <= 4 && Math.abs(y - pos.getY()) <= 5)
                return true;
            return bounds.intersects(x, y, z, x + 1, y + 1, z + 1);
        }
    }

    static boolean moved(BlockPos previous, Vec3 eye) {
        return previous == null || Vec3.atLowerCornerOf(previous).distanceToSqr(eye) > 9;
    }

    // Iris updates this uniform every frame. A turn inside the current
    // three-block margin needs no texture upload.
    static Vector4f view() {
        if (CHUNKS.isEmpty()) {
            if (!ACTIVE.isEmpty()) {
                ACTIVE.clear();
                CACHE.clear();
                hasCandles = false;
            }
            return OFF;
        }
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (moved(centre, eye)) {
            centre = BlockPos.containing(eye);
            dirty = true;
        }
        if (dirty) select();
        if (ACTIVE.isEmpty() || GRID.height() == 0) return OFF;
        return new Vector4f((float) (eye.x - centre.getX() + 40), (float) (eye.y - centre.getY() + 40),
                (float) (eye.z - centre.getZ() + 40), ACTIVE.size());
    }

    private static void select() {
        dirty = false;
        ACTIVE.clear();
        hasCandles = false;
        CACHE.keySet().removeIf(p -> !near(p));
        var viewCentre = Vec3.atLowerCornerOf(centre);
        int cx = centre.getX() >> 4, cz = centre.getZ() >> 4;
        for (int x = cx - 3; x <= cx + 3; x++) for (int z = cz - 3; z <= cz + 3; z++) {
            var lamps = CHUNKS.get(ChunkPos.asLong(x, z));
            if (lamps == null) continue;
            for (BlockPos pos : lamps) {
                if (!near(pos)) continue;
                var lamp = CACHE.get(pos);
                if (lamp == null) {
                    BlockState state = owner.getBlockState(pos);
                    if (!lit(state)) continue;
                    lamp = describe(owner, pos, state);
                    CACHE.put(pos, lamp);
                }
                if (lamp.bounds.distanceToSqr(viewCentre) > RECEIVER_RANGE * RECEIVER_RANGE) continue;
                ACTIVE.add(lamp);
                hasCandles |= lamp.cone.w < 0;
            }
        }
        if (ACTIVE.isEmpty()) return;
        GRID.pack(ACTIVE, centre.offset(-40, -40, -40), LightGridTexture.maxRows());
        if (GRID.height() == 0) {
            LOG.warn("[oikos] Even the original room light lists exceed this texture's capacity. "
                    + "Using ordinary blocklight until the grid fits again.");
            return;
        }
        LightGridTexture.upload(GRID.pixels(), LightGrid.WIDTH, GRID.height());
    }

    static Lamp describe(BlockGetter world, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof WineRackBlock) {
            // The lens in tools/wine/generate.cjs sits at y=60, 2.5 units behind
            // the glass. Each case receives only its own strip, including in a stack.
            var front = state.getValue(WineRackBlock.FACING);
            var strip = Vec3.atBottomCenterOf(pos).add(0, 60d / 64, 0).relative(front, -2.5 / 64);
            var caseBounds = recess(new AABB(pos), front, .5);
            var tag = new Matrix4f().zero().m03(-1 - front.get2DDataValue());
            return new Lamp(pos, strip, tag, OFF, caseBounds, OFF, EMPTY);
        }
        var origin = PictureLightBlock.source(world, pos, state);
        var fixture = ((PictureLightBlock) state.getBlock()).fixture();
        Direction front = PictureLightBlock.facing(state);
        boolean large = PictureLightBlock.large(state);
        boolean grand = PictureLightBlock.grand(state);
        var optics = optics(fixture);
        if (large) {
            optics.x *= 2;
            optics.y *= 1.25f;
            optics.z *= 1.35f;
            if (fixture == LightFixture.MODERN_PENDANT) {
                // Two parallel 112/64 bars cover a wider strip across the table.
                optics.x = .65f;
                optics.w = 12f / 64;
            } else if (fixture == LightFixture.MODERN_WALL) {
                optics.w = -6f / 64;
            } else if (fixture == LightFixture.GEORGIAN_WALL) {
                optics.w *= 2;
            }
        }
        // Grand's seven tapers share one soft light centred on their mean height.
        // RMS of the wick offsets (0, ±13, ±26.5, ±40) gives the effective radius.
        var cone = grand ? candleProfile(26.57f/64, 4.75f, .50f, 9f) : profile(fixture, large);
        double depth = PictureLightBlock.sourceDepth(state);
        if (fixture.mount == LightFixture.Mount.WALL) {
            // A fitting can sit at the lip or inside a niche. The back of
            // the wash stays on the stone while the aperture moves.
            var wall = pos.relative(front.getOpposite());
            double niche = Math.max(alcoveDepth(world.getBlockState(wall), front),
                    alcoveDepth(world.getBlockState(wall.below()), front));
            if (niche > 0) depth += Math.max(0, niche - PictureLightBlock.inset(world, pos, state));
        }
        var bounds = bounds(origin, front, fixture, optics, cone, depth);
        var shadows = shadows(world, origin, front, fixture, bounds, depth, cone.y);
        // Only wall fittings use the fractional tag for depth. For desk
        // lamps it carries a half-step, with no wider grid record.
        if (PictureLightBlock.diagonal(state)) shadows.data.m03(shadows.data.m03() + .5f);
        if (fixture.flames != null) CandleFlicker.weights(optics, fixture, large, grand, pos);
        return new Lamp(pos, origin, shadows.data, cone, shadows.receivers, optics, shadows.extra);
    }

    static Vector4f profile(LightFixture fixture) {
        return profile(fixture, false);
    }

    static Vector4f profile(LightFixture fixture, boolean large) {
        if (large && fixture.flames != null) return switch (fixture) {
            // One radial calculation per fitting. The desk tripod uses the
            // effective radius of its central flame and two outboard tapers.
            case GOTHIC_DESK -> candleProfile(11.5f/64, 2.25f, .21f, 5.2f);
            case GOTHIC_WALL -> candleProfile(22f/64, 2.75f, .21f, 4.8f);
            case GOTHIC_PENDANT -> candleProfile(63.84f/64, 3.875f, .71f, 7.8f);
            default -> throw new IllegalArgumentException(fixture.id);
        };
        // A negative W distinguishes a radial candle from the two cone axes.
        var flames = fixture.flames;
        if (flames != null) return candleProfile((float) flames.halfSpan() / 64, flames.reach(), flames.softness(), flames.power());
        float span = fixture.spread * fixture.aspect;
        float spread = fixture.spread;
        if (large && !fixture.spotlight()) {
            // The fixed 20° spotlight uses the same circular cutoff at all
            // depths. Only adjustable fittings widen when enlarged.
            span *= 1.1f;
            spread *= fixture == LightFixture.MODERN_PENDANT ? 1.45f : 1.1f;
        }
        return new Vector4f(fixture.slope, fixture.reach, 1 / span, 1 / spread);
    }

    private static Vector4f candleProfile(float span, float reach, float softness, float power) {
        // A quarter of the previous steady output, retaining the relative strength of each group.
        float output = .25f * power * softness / (1 + span * span + softness);
        return new Vector4f(span, reach, softness, -output);
    }

    // Half-length of the opening, diffuser radius, output and height relative
    // to the main aperture. With no diffuser W is available for twin-aperture
    // centres, positive along depth (pendant) or negative across (sconce).
    static Vector4f optics(LightFixture fixture) {
        // With zero diffuser radius, Z gives the focused beam's gain.
        if (fixture.spotlight()) return new Vector4f(0, 0, 1.7f, 0);
        return switch (fixture) {
            // Use one source at the bulb, with soft spill centred on the fabric or glass.
            case GEORGIAN_TABLE -> new Vector4f(0, 1.8f, 1.4f, .02f);
            case MODERN_TABLE -> new Vector4f(0, 1.6f, 1.12f, .065f);
            case GOTHIC_TABLE -> new Vector4f(0, 1.7f, 1.35f, .04f);
            case GEORGIAN_WALL -> new Vector4f(0, 1.65f, 1.5f, -.085f);
            case GEORGIAN_PENDANT -> new Vector4f(0, 2.3f, .85f, -.125f);
            // Soft light over the ceiling and nearby walls shares the downward beam's shadow ray.
            case GEORGIAN_FLUSH -> new Vector4f(0, 2.6f, .6f, .075f);
            case MODERN_FLUSH -> new Vector4f(0, 2.6f, .6f, 0);
            case MODERN_PENDANT -> new Vector4f(.65f, 0, 0, 0);
            case GEORGIAN_PICTURE -> new Vector4f(.225f, 0, 0, 0);
            case MODERN_PICTURE -> new Vector4f(.20f, 0, 0, 0);
            case GEORGIAN_DESK -> new Vector4f(.13f, 0, 0, 0);
            case MODERN_DESK -> new Vector4f(.06f, 0, 0, 0);
            default -> new Vector4f(0f);
        };
    }

    static AABB bounds(Vec3 origin, Direction facing, LightFixture fixture) {
        return bounds(origin, facing, fixture, optics(fixture), profile(fixture), fixture.sourceDepth / 64);
    }

    private static AABB bounds(Vec3 origin, Direction facing, LightFixture fixture, Vector4f optics,
                              Vector4f cone, double depth) {
        float reach = cone.y;
        // Clip to the front plane before gathering occluders. A recessed light
        // and its supporting panel can share a voxel.
        boolean picture = fixture.picture();
        boolean wall = fixture.mount == LightFixture.Mount.WALL;
        double radius = picture ? 1.65 + optics.x : fixture.flames != null ? reach : Math.min(3.5, Math.abs(reach)
                * (1 / Math.min(cone.z, cone.w) + Math.abs(cone.x)) + .1 + optics.x + Math.abs(optics.w));
        radius = Math.max(radius, optics.y);
        double shift = optics.y > 0 ? optics.w : 0;
        double low = fixture.flames != null ? -radius : Math.min(reach, shift - optics.y);
        double high = Math.max(reach, shift + optics.y);
        double back = wall ? -depth : -radius;
        // Both picture shades throw back from the aperture to the mounted face.
        double front = picture ? 0 : radius;
        int dx = facing.getStepX(), dz = facing.getStepZ();
        return new AABB(dx == 0 ? -radius : dx * back, low, dz == 0 ? -radius : dz * back,
                dx == 0 ? radius : dx * front, high, dz == 0 ? radius : dz * front).move(origin);
    }

    static Matrix4f volume(BlockGetter world, Vec3 origin, Direction facing, LightFixture fixture) {
        return shadows(world, origin, facing, fixture, bounds(origin, facing, fixture), fixture.sourceDepth / 64).data;
    }

    static Shadows shadows(BlockGetter world, Vec3 origin, Direction facing, LightFixture fixture, AABB beam, double depth) {
        return shadows(world, origin, facing, fixture, beam, depth, LightFixture.REACH);
    }

    private static Shadows shadows(BlockGetter world, Vec3 origin, Direction facing, LightFixture fixture,
                                   AABB beam, double depth, float reach) {
        boolean wall = fixture.mount == LightFixture.Mount.WALL;
        boolean spot = fixture.spotlight();
        boolean diffuser = optics(fixture).y > 0;
        // Normally the wash ends inside the carved support. A door alongside
        // that support can sit farther back, in the next block's arch.
        double recess = 0;
        boolean recessedDoor = false;
        if (wall) {
            var plate = origin.relative(facing, -depth);
            var pos = BlockPos.containing(plate.relative(facing, -1.0 / 64));
            var support = world.getBlockState(pos);
            if (PanellingBlock.panelFace(support, facing) != null) {
                recess = Math.min(8.5, 4 * support.getValue(PanellingBlock.LAYERS)) / 64;
                double behind = adjacentDoorRecess(world, pos, plate, facing);
                if (behind > recess) {
                    // The fractional part of the facing tag encodes less than two blocks.
                    recess = Math.min(behind, 2 - 1.0 / 64 - depth);
                    recessedDoor = true;
                }
            }
        }
        AABB receivers = recess == 0 ? beam :
                beam.expandTowards(-facing.getStepX() * recess, 0, -facing.getStepZ() * recess);
        // When the wash passes the panel midpoint its timber must now cast
        // a real shadow. This still lets rays travel around its exposed edge.
        AABB bounds = recessedDoor ? receivers : beam;
        var boxes = new ArrayList<AABB>();
        var slatted = new ArrayList<AABB>();
        // Treads and cornices reach sideways. Sofa backs and cisterns can
        // enter the beam from below even when the owner's cell misses it.
        BlockPos.betweenClosedStream(bounds.inflate(1, 0, 1).expandTowards(0, -SofaShadows.OVERHANG, 0)).forEach(pos -> {
            boolean outside = pos.getX() + 1 <= bounds.minX || pos.getX() >= bounds.maxX
                    || pos.getZ() + 1 <= bounds.minZ || pos.getZ() >= bounds.maxZ;
            boolean pivotOnly = outside;
            if (fixture.flames != null) {
                double dx = Math.max(0, Math.abs(pos.getX() + .5 - origin.x) - .5);
                double dy = Math.max(0, Math.abs(pos.getY() + .5 - origin.y) - .5);
                double dz = Math.max(0, Math.abs(pos.getZ() + .5 - origin.z) - .5);
                if (dx * dx + dy * dy + dz * dz >= reach * reach) {
                    pivotOnly = true;
                    dx = Math.max(0, dx - 1);
                    dy = Math.max(0, dy - SofaShadows.OVERHANG);
                    dz = Math.max(0, dz - 1);
                    if (dx * dx + dy * dy + dz * dz >= reach * reach) return;
                }
            }
            if (spot) {
                // The lens can share a cell with a carved coffer or cover
                // whose collision box would black out the light. Even at the
                // lowest edge of that cell the cone fits within the mount.
                double drop = origin.y - pos.getY();
                if (drop < 1) return;
                // Cull whole cells outside the cone before querying the world.
                double dx = Math.max(0, Math.abs(pos.getX() + .5 - origin.x) - .5);
                double dz = Math.max(0, Math.abs(pos.getZ() + .5 - origin.z) - .5);
                double radius = drop * fixture.spread;
                if (dx * dx + dz * dz > radius * radius) {
                    pivotOnly = true;
                    if (dx > radius + 1 || dz > radius + 1) return;
                }
            }
            if (world instanceof ClientLevel level && !level.hasChunkAt(pos)) return;
            BlockState state = world.getBlockState(pos);
            if (state.getBlock() instanceof SofaBlock) {
                if (outside || spot && pivotOnly || pos.getY() + 1 + SofaShadows.OVERHANG <= bounds.minY) return;
                var section = SofaBlock.section(world, pos, state);
                boolean above = origin.y > pos.getY() + 1 + SofaShadows.OVERHANG;
                for (var core : SofaShadows.boxes(state, section, diffuser && above)) {
                    var box = core.move(pos);
                    if (fixture.flames != null && box.distanceToSqr(origin) >= reach * reach) continue;
                    addBox(boxes, bounds, origin, box);
                }
                return;
            }
            if (state.getBlock() instanceof BathroomBlock) {
                // Picking bounds include open air, basin interiors and glass.
                int joins = BathroomBlock.joins(world, pos, state);
                for (var core : BathroomShadows.boxes(state, joins)) addBox(boxes, bounds, origin, core.move(pos));
                return;
            }
            if (pos.getY() + 1 <= bounds.minY) return;
            if (state.getBlock() instanceof SpiralStairBlock) {
                for (var core : SpiralShadows.boxes(state)) addBox(boxes, bounds, origin, core.move(pos));
                return;
            }
            if (state.isAir() || state.getBlock() instanceof TransparentBlock || state.getBlock() instanceof IronBarsBlock
                    || state.getBlock() instanceof WindowBlock) return;
            var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            boolean stoneCornice = isThemeliosCornice(id);
            if (pivotOnly && !stoneCornice) return;
            if (state.getBlock() instanceof BlindBlock) {
                var position = state.getValue(BlindBlock.POSITION);
                if (position == BlindBlock.Position.RAISED) return;
                var volume = BlindBlock.shadow(state.setValue(BlindBlock.POSITION, BlindBlock.Position.CLOSED))
                        .bounds();
                if (position == BlindBlock.Position.CLOSED) {
                    // The closed board spans 4.65..5.35 of the 10/64 picking depth.
                    // Keep the packed plane inside the wood on both sides.
                    var front = state.getValue(BlindBlock.FACING);
                    volume = volume.deflate(Math.abs(front.getStepX()) * 4.75/64, 0,
                            Math.abs(front.getStepZ()) * 4.75/64);
                }
                addBox(position == BlindBlock.Position.TILTED ? slatted : boxes, bounds, origin, volume.move(pos));
                return;
            }
            if (state.getBlock() instanceof PanelDoorBlock && !BookshelfDoorBlock.isOpen(state)) {
                addBox(boxes, receivers, origin, closedDoorCore(world, pos, state));
                return;
            }
            if (state.getBlock() instanceof PanellingBlock) {
                int mask = PanellingBlock.faceMask(state);
                for (var core : PanelCores.BOXES[mask][state.getValue(PanellingBlock.LAYERS) - 1]) {
                    addBox(boxes, bounds, origin, core.move(pos));
                }
                return;
            }
            if (isAlcove(id) && state.hasProperty(PictureLightBlock.FACING)) {
                alcoveShadows(state, pos, boxes, bounds, origin);
                return;
            }
            if (state.getBlock() instanceof PictureLightBlock light && light.fixture() == LightFixture.MODERN_TABLE) {
                // The bronze cube is opaque even when the lamp is off. Keep its
                // chamfer outside the volume so the bevel still catches light.
                double foot = pos.getY() - PictureLightBlock.deskDrop64(world, pos) / 64.0;
                boolean large = PictureLightBlock.large(state);
                double x = pos.getX() + .5, z = pos.getZ() + .5, r = (large ? 11.81 : 7.81) / 64;
                double top = (large ? 24.19 : 16.19) / 64;
                addBox(boxes, bounds, origin, new AABB(x-r, foot+.57/64, z-r, x+r, foot+top, z+r));
                return;
            }
            var shape = state.getBlock() instanceof JoineryBlock ? JoineryBlock.shadow(state, world, pos)
                    : state.getCollisionShape(world, pos);
            if (shape.isEmpty()) return;
            if (state.getBlock() instanceof BedroomFurniture) {
                // A single envelope would block the air over the mattress and
                // across the kneehole. Inset the solid cores inside the carved
                // faces, keeping the shared edges of adjacent cells closed.
                double inset = state.getBlock() instanceof FourPosterBedBlock ? 3 / 64.0 : 1 / 64.0;
                shape.forAllBoxes((x0, y0, z0, x1, y1, z1) -> {
                    double dx = Math.min(inset, (x1 - x0) / 4);
                    double dy = Math.min(inset, (y1 - y0) / 4);
                    double dz = Math.min(inset, (z1 - z0) / 4);
                    addBox(boxes, bounds, origin, new AABB(
                            x0 == 0 ? 0 : x0 + dx, y0 == 0 ? 0 : y0 + dy, z0 == 0 ? 0 : z0 + dz,
                            x1 == 1 ? 1 : x1 - dx, y1 == 1 ? 1 : y1 - dy, z1 == 1 ? 1 : z1 - dz).move(pos));
                });
                return;
            }
            // Keep openings and the space below each cornice course clear.
            // One enclosing box fills the inside of an L-shaped corner.
            if (stoneCornice || BookshelfDoorBlock.isOpen(state) || state.getBlock() instanceof CorniceBlock
                    || state.getBlock() instanceof JoineryBlock) {
                shape.forAllBoxes((x0, y0, z0, x1, y1, z1) -> addBox(boxes, bounds, origin,
                        new AABB(x0, y0, z0, x1, y1, z1).move(pos)));
                return;
            }
            AABB box = shape.bounds().move(pos);
            if (isSculpture(id)) {
                box = sculptureCore(box);
            } else if (state.getBlock() instanceof CabinetBlock cabinet) {
                // The collision plane is outside the carved door. Keep the
                // back opaque but let rays reach recessed panels and contents.
                boolean exposed = state.getValue(CabinetBlock.OPEN) || cabinet.style().equals("glazed");
                box = recess(box, state.getValue(CabinetBlock.FACING), exposed ? .9375 : .1875);
            } else if (state.getBlock() instanceof BookshelfDoorBlock) {
                // The solid rear board sits just inside the back of the leaf.
                var front = state.getValue(BookshelfBlock.FACING);
                box = recess(recess(box, front, 13.5/64), front.getOpposite(), .75/64);
            } else if (state.getBlock() instanceof BookshelfBlock) {
                // At a shallow door the two back boards sit on different planes.
                // The full shelf's end board closes the diagonal path between them.
                var axis = state.getValue(BookshelfBlock.FACING).getAxis();
                for (var side : Direction.values()) {
                    if (side.getAxis() == axis) continue;
                    if (world.getBlockState(pos.relative(side)).getBlock() instanceof BookshelfDoorBlock) {
                        addBox(boxes, bounds, origin, recess(box, side.getOpposite(), 61.0 / 64));
                    }
                }
                box = axis == Direction.Axis.X ? box.deflate(.4, 0, 0) : box.deflate(0, 0, .4);
            } else if (state.getBlock() instanceof CofferedCeilingBlock) {
                // Stop an uplighter at the deck, leaving the carved recess visible.
                // A whole run still merges to one shadow box.
                double deck = pos.getY() + CofferedCeilingBlock.deck(state.getValue(BlockStateProperties.LAYERS));
                box = new AABB(box.minX, deck, box.minZ, box.maxX, box.maxY, box.maxZ);
            }
            addBox(boxes, bounds, origin, box);
        });
        // Merge contiguous strips before packing. Most rooms then fit inline.
        if (boxes.size() > 4) {
            for (var axis : Direction.Axis.values()) merge(boxes, axis);
        }
        boxes.sort(Comparator.comparingDouble(box -> box.distanceToSqr(Vec3.ZERO)));
        int solidCount = boxes.size();
        if (slatted.size() > 1) for (var axis : Direction.Axis.values()) merge(slatted, axis);
        boxes.addAll(slatted);
        float tag = facing.get2DDataValue() + 1;
        if (wall) {
            // Pack two blocks of depth into the fractional part. An extended
            // arm over an alcove must never carry into the next facing.
            // Tags 1-4 select the wall wash, 5-8 the other wall fixtures.
            if (!fixture.picture()) tag += 4;
            tag += (float) ((depth + recess) * .5);
        } else {
            tag += 8;
        }
        Matrix4f data = new Matrix4f().zero().m03(tag);
        float[] extra = boxes.size() <= 4 ? EMPTY : new float[((boxes.size() - 1) / 4) * 12];
        for (int i = 0; i < boxes.size(); i++) {
            AABB b = boxes.get(i);
            float x = pack(b.minX, b.maxX), y = pack(b.minY, b.maxY), z = pack(b.minZ, b.maxZ);
            // The packed intervals are positive. A negative X marks a slatted volume.
            if (i >= solidCount) x = -x;
            if (i < 4) {
                data.set(1, i, x).set(2, i, y).set(3, i, z);
            } else {
                int at = (i / 4 - 1)*12 + i % 4;
                extra[at] = x;
                extra[at + 4] = y;
                extra[at + 8] = z;
            }
        }
        return new Shadows(data, extra, receivers);
    }

    // Preserve the empty space inside a corner. At a shared edge clip both
    // cores behind the carving, so one board cannot black out its neighbour.
    private static final class PanelCores {
        private static final AABB[][][] BOXES = new AABB[64][8][];
        static {
            var faces = Direction.values();
            for (int mask = 1; mask < 64; mask++) for (int layers = 1; layers <= 8; layers++) {
                // Modern fields are the deepest (8.2/64). Use the mesh's own
                // compression for thin boards before packing the shadow interval.
                double inset = layers < 3 ? PanellingBlock.recess(8.2f / 64, layers, false) : .14;
                var shell = new AABB(BlockPos.ZERO);
                boolean solid = layers == 8;
                for (var face : faces) {
                    if ((mask & PanellingBlock.bit(face)) == 0) continue;
                    shell = recess(shell, face, inset);
                    if (layers >= 4 && (mask & PanellingBlock.bit(face.getOpposite())) != 0) solid = true;
                }
                var boxes = new AABB[solid ? 1 : Integer.bitCount(mask)];
                int i = 0;
                for (var face : faces) {
                    if ((mask & PanellingBlock.bit(face)) == 0) continue;
                    var back = face.getOpposite();
                    // At full depth both broad faces lie on the cell boundary.
                    double cut = (mask & PanellingBlock.bit(back)) == 0 ? inset : 0;
                    if (layers == 8) shell = recess(shell, back, cut);
                    if (!solid) boxes[i++] = recess(shell, back, 1 - layers / 8d + cut);
                }
                if (solid) boxes[0] = shell;
                BOXES[mask][layers-1] = boxes;
            }
        }
    }

    private static double adjacentDoorRecess(BlockGetter world, BlockPos support, Vec3 plate, Direction front) {
        var across = front.getClockWise();
        int seat = 0;
        for (int side = -1; side <= 1; side += 2) {
            var at = support.relative(across, side);
            if (world instanceof ClientLevel level && !level.hasChunkAt(at)) continue;
            var state = world.getBlockState(at);
            if (state.getBlock() instanceof PanelDoorBlock && state.getValue(PanelDoorBlock.FACING) == front
                    && PanelDoorBlock.mount(state).recessed()) {
                seat = Math.max(seat, PanelDoorBlock.depth(world, at, state));
            }
        }
        if (seat == 0) return 0;
        // Seat is measured from the front of the owner's cell. The plate
        // follows the layer count and optional manual offset. Stop inside
        // the timber core so the arch behind it adds no extra shadow boxes.
        double toCentre = plate.subtract(Vec3.atCenterOf(support)).dot(Vec3.atLowerCornerOf(front.getNormal()));
        return toCentre + doorCoreDepth(seat);
    }

    // Inward distance from the centre of the owning block. The projecting
    // Georgian arch face extends 0.36/64 behind the wall plane.
    private static double doorCoreDepth(int seat) {
        return (seat - 32 + (seat == PanelDoorBlock.GEORGIAN_DEPTH ? .625 : 0)) / 64.0;
    }

    private static AABB closedDoorCore(BlockGetter world, BlockPos pos, BlockState state) {
        // The 8/64 picking slab covers the carving. Both faces are cut up to
        // 3.2/64 into it. Only the uninterrupted timber between them casts a
        // shadow. Keep full width and height so neighbouring pieces still seal.
        var front = state.getValue(PanelDoorBlock.FACING);
        int seat = PanelDoorBlock.depth(world, pos, state);
        boolean projecting = seat == PanelDoorBlock.GEORGIAN_DEPTH;
        // Put one packed depth unit (1/256) just behind that face, still
        // inside the back rail. Other leaves have a centred 1/64 core.
        double offset = -doorCoreDepth(seat);
        double inset = .5 - (projecting ? .125 : .5) / 64;
        var box = new AABB(pos).move(front.getStepX() * offset, 0, front.getStepZ() * offset);
        return front.getAxis() == Direction.Axis.X ? box.deflate(inset, 0, 0) : box.deflate(0, 0, inset);
    }

    private static boolean overhangs(BlockState state) {
        return state.getBlock() instanceof SpiralStairBlock
                || isThemeliosCornice(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    private static boolean isThemeliosCornice(ResourceLocation id) {
        return id.getNamespace().equals("themelios")
                && (id.getPath().endsWith("_cornice_large") || id.getPath().endsWith("_cornice_small"));
    }

    static boolean isSculpture(ResourceLocation id) {
        if (!id.getNamespace().equals("daedalon")) return false;
        String name = id.getPath();
        return name.endsWith("_bust") || name.endsWith("_statue") || name.startsWith("statue_");
    }

    static AABB sculptureCore(AABB box) {
        // Daedalon renders an OBJ inside the selection volume. A solid
        // bounding box shadows the face before the ray reaches the mesh.
        return box.deflate(.30 * box.getXsize(), .20 * box.getYsize(), .30 * box.getZsize());
    }

    // Erydon's inner lining is at 6.60/16 from the rear. Leave a small
    // allowance for carving and quantisation, as with the panelled walls.
    private static final double ALCOVE_DEPTH = 10.0 / 16;

    private static boolean isAlcove(ResourceLocation id) {
        return id.getNamespace().equals("erydon") && id.getPath().contains("_alcove_");
    }

    private static double alcoveDepth(BlockState state, Direction front) {
        if (!state.hasProperty(PictureLightBlock.FACING) || state.getValue(PictureLightBlock.FACING) != front) return 0;
        // Both ERYDON and Oikos use a two-sixteenth rear lining.
        if (state.getBlock() instanceof JoineryBlock frame && frame.form.equals("alcove")) return 14 / 16.;
        return isAlcove(BuiltInRegistries.BLOCK.getKey(state.getBlock())) ? ALCOVE_DEPTH : 0;
    }

    private static void alcoveShadows(BlockState state, BlockPos pos, ArrayList<AABB> boxes, AABB bounds, Vec3 origin) {
        String span = "single", part = "single";
        for (var entry : state.getValues().entrySet()) {
            switch (entry.getKey().getName()) {
                case "span" -> span = entry.getValue().toString();
                case "part" -> part = entry.getValue().toString();
            }
        }
        alcoveShadows(new AABB(pos), state.getValue(PictureLightBlock.FACING), span, part, boxes, bounds, origin);
    }

    static void alcoveShadows(AABB cell, Direction front, String span, String part,
                              ArrayList<AABB> boxes, AABB bounds, Vec3 origin) {
        // One shared back and only the outer jambs. The collision box
        // otherwise spans all three bays, including the empty opening.
        addBox(boxes, bounds, origin, recess(cell, front, ALCOVE_DEPTH));
        double width = span.equals("left") || span.equals("right") ? 1.0/16 : .4/16;
        if (span.equals("single") || span.endsWith("left")) {
            addBox(boxes, bounds, origin, recess(cell, front.getCounterClockWise(), 1 - width));
        }
        if (span.equals("single") || span.endsWith("right")) {
            addBox(boxes, bounds, origin, recess(cell, front.getClockWise(), 1 - width));
        }
        if (part.equals("single") || part.equals("top")) {
            addBox(boxes, bounds, origin, recess(cell, Direction.DOWN, 15.25/16));
        }
    }

    private static AABB recess(AABB box, Direction front, double depth) {
        return box.contract(front.getStepX() * depth, front.getStepY() * depth, front.getStepZ() * depth);
    }

    private static void addBox(ArrayList<AABB> boxes, AABB bounds, Vec3 origin, AABB box) {
        if (box.intersects(bounds)) boxes.add(box.intersect(bounds).move(-origin.x, -origin.y, -origin.z));
    }

    private static void merge(List<AABB> boxes, Direction.Axis axis) {
        var b = Direction.Axis.values()[(axis.ordinal() + 1) % 3];
        var c = Direction.Axis.values()[(axis.ordinal() + 2) % 3];
        boxes.sort(Comparator.<AABB>comparingDouble(box -> box.min(b)).thenComparingDouble(box -> box.max(b))
                .thenComparingDouble(box -> box.min(c)).thenComparingDouble(box -> box.max(c))
                .thenComparingDouble(box -> box.min(axis)));
        int out = 0;
        AABB run = boxes.get(0);
        for (int i = 1; i < boxes.size(); i++) {
            AABB next = boxes.get(i);
            if (run.max(axis) == next.min(axis) && run.min(b) == next.min(b)
                    && run.max(b) == next.max(b) && run.min(c) == next.min(c) && run.max(c) == next.max(c)) {
                run = run.minmax(next);
            } else {
                boxes.set(out++, run);
                run = next;
            }
        }
        boxes.set(out++, run);
        boxes.subList(out, boxes.size()).clear();
    }

    // One float holds two 12-bit endpoints at 1/256 block precision. The
    // interval is nonempty and clipped to [-8,8], so the low endpoint is
    // 0..4095 and the high one is 1..4096. Codes 1..2^24 are exact and
    // zero stays available as the end marker. See picture_light.glsl.
    static float pack(double min, double max) {
        // Subtracting a fractional lamp origin after clipping can yield 8 + one ULP.
        // Code 4097 would carry into the lower endpoint and decode the top as -7.996.
        double low = Math.max(0, Math.min(4095, Math.floor((min + 8) * 256)));
        double high = Math.max(1, Math.min(4096, Math.ceil((max + 8) * 256)));
        return (float) (low * 4096 + high);
    }
}

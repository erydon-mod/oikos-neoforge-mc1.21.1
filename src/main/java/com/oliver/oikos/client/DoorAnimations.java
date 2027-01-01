package com.oliver.oikos.client;

import com.oliver.oikos.BookshelfDoorBlock;
import com.oliver.oikos.CabinetBlock;
import com.oliver.oikos.HingeMotion;
import com.oliver.oikos.PanelDoorBlock;
import com.oliver.oikos.WineRackBlock;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.model.WrapperBakedModel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import static com.oliver.oikos.BookshelfDoorBlock.*;

/**
 * Cabinets, wine racks, panel doors and hidden bookshelves share a single transient draw list.
 * Chunk workers read the target and frame only. Meshes, animation and cleanup
 * are owned by the client thread. No block entities or extra door packets.
 */
public final class DoorAnimations {
    static final int RANGE = 64;
    private static final ConcurrentHashMap<BlockPos, Motion> MOVING = new ConcurrentHashMap<>();
    private static ClientLevel owner;

    private DoorAnimations() {}

    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(DoorAnimations::finish);
        WorldRenderEvents.AFTER_ENTITIES.register(DoorAnimations::draw);
    }

    static OpenDoorModel moving(BlockPos pos, BlockState state) {
        return movingModel(pos, state) instanceof OpenDoorModel door ? door : null;
    }

    static BakedModel movingModel(BlockPos pos, BlockState state) {
        if (MOVING.isEmpty()) return null;
        Motion motion = MOVING.get(pos);
        return motion != null && motion.target == state ? motion.model : null;
    }

    static final class Motion {
        final BlockState target, modelState;
        final BakedModel model;
        final HingeMotion swing;
        final AABB bounds;
        int mask = -1, distance, rim, depth, retractRows;
        Mesh leaf;

        Motion(BlockPos pos, BlockState target, BlockState modelState, BakedModel model, HingeMotion swing) {
            this.target = target;
            this.modelState = modelState;
            this.model = model;
            this.swing = swing;
            bounds = new AABB(pos).inflate(1, 0, 1);
        }

        // Neighbouring updates can arrive later in the same packet. Select
        // the hinge at draw time, not halfway through a connected panel edit.
        Mesh leaf(OpenDoorModel door, Renderer renderer, BlockPos pos, int currentMask) {
            if (mask != currentMask) {
                mask = currentMask;
                leaf = door.movingLeaf(renderer, modelState, pos, mask);
            }
            return leaf;
        }
    }

    public static void changed(ClientLevel world, BlockPos pos, BlockState before, BlockState after) {
        if (before == after) return;
        if (owner != null && owner != world) {
            MOVING.clear();
            owner = null;
        }
        Minecraft client = Minecraft.getInstance();
        boolean cabinet = before.getBlock() instanceof CabinetBlock || before.getBlock() instanceof WineRackBlock;
        Motion next = null;
        if (world == client.level && pos.closerToCenterThan(client.gameRenderer.getMainCamera().getPosition(), RANGE)) {
            if (RendererAccess.INSTANCE.getRenderer() != null) {
                Motion last = MOVING.get(pos);
                HingeMotion previous = last != null && last.target == before ? last.swing : null;
                next = motion(pos, before, after, previous, HingeMotion.now(), client.getBlockRenderer()::getBlockModel);
            }
        }
        if (next == null) {
            MOVING.remove(pos);
        } else {
            owner = world;
            MOVING.put(pos.immutable(), next);
        }
        // Prioritise the handoff near the player. Otherwise a queued chunk
        // upload can show both poses in the same frame.
        if (next != null && pos.closerToCenterThan(client.gameRenderer.getMainCamera().getPosition(), 16)) {
            HingeMotion.requestRedraw(pos);
            world.sendBlockUpdated(pos, before, after, Block.UPDATE_IMMEDIATE);
        } else if ((cabinet || before.getBlock() instanceof PanelDoorBlock) && after.is(before.getBlock())) {
            // Shared JSON models can hide changes to inlays, stacks, offsets
            // and distant open/closed poses from vanilla's redraw check.
            world.sendBlockUpdated(pos, before, after, Block.UPDATE_CLIENTS);
        }
    }

    // Continuity can add both connected-texture and emissive wrappers after
    // our bake. Stop at the hinge model, which itself wraps the JSON fallback.
    static BakedModel hingeModel(BakedModel model) {
        for (int i = 0; i < 16 && model instanceof WrapperBakedModel wrapper; i++) {
            if (model instanceof PanelDoorModel || model instanceof CabinetModel
                    || model instanceof WineRackModel || model instanceof OpenDoorModel) break;
            model = wrapper.getWrappedModel();
        }
        return model;
    }

    static Motion motion(BlockPos pos, BlockState before, BlockState after, HingeMotion previous,
                         long tick, Function<BlockState, BakedModel> lookup) {
        if (before.getBlock() instanceof CabinetBlock) {
            var swing = CabinetRenderer.transition(before, after, previous, tick);
            if (swing == null) return null;
            var model = hingeModel(lookup.apply(after));
            return model instanceof CabinetModel ? new Motion(pos, after, after, model, swing) : null;
        }
        if (before.getBlock() instanceof WineRackBlock) {
            if (!WineRackBlock.matches(before, after)) return null;
            boolean open = after.getValue(WineRackBlock.OPEN);
            // A linked switch can change the light halfway through a swing.
            var swing = before.getValue(WineRackBlock.OPEN) == open ? previous : HingeMotion.begin(tick, open, previous);
            if (swing == null) return null;
            var model = hingeModel(lookup.apply(after));
            return model instanceof WineRackModel ? new Motion(pos, after, after, model, swing) : null;
        }
        if (!samePanel(before, after)) return null;
        boolean opening = after.getValue(OPEN);
        boolean toggled = before.getValue(OPEN) != opening;
        if (before.getBlock() instanceof PanelDoorBlock) {
            // A connected run can send a second carving update in the same tick.
            // Retarget the leaf without restarting or cancelling its swing.
            var swing = toggled ? HingeMotion.begin(tick, opening, previous) : previous;
            if (swing == null) return null;
            var model = hingeModel(lookup.apply(after));
            return model instanceof PanelDoorModel ? new Motion(pos, after, after, model, swing) : null;
        }
        if (!toggled || (before.getValue(FACING) != after.getValue(FACING) && openingSide(before) != after.getValue(FACING))) {
            return null;
        }
        // Hidden leaves are baked with their open frame, including during closing.
        BlockState modelState = opening ? after : before;
        var model = hingeModel(lookup.apply(modelState));
        if (!(model instanceof OpenDoorModel door) || door.isVanillaAdapter()) return null;
        return new Motion(pos, after, modelState, model, HingeMotion.begin(tick, opening, previous));
    }

    private static void finish(Minecraft client) {
        if (owner == null) return;
        if (owner != client.level) {
            MOVING.clear();
        } else {
            var world = owner;
            long tick = HingeMotion.now();
            MOVING.forEach((pos, motion) -> {
                if (!world.hasChunkAt(pos) || world.getBlockState(pos) != motion.target) {
                    MOVING.remove(pos);
                } else if (motion.swing.done(tick)
                        || hingeModel(client.getBlockRenderer().getBlockModel(motion.modelState)) != motion.model) {
                    MOVING.remove(pos);
                    if (pos.closerToCenterThan(client.gameRenderer.getMainCamera().getPosition(), 16)) {
                        HingeMotion.requestRedraw(pos);
                        world.sendBlockUpdated(pos, motion.target, motion.target, Block.UPDATE_IMMEDIATE);
                    } else {
                        // At a distance, queue just this section at normal priority.
                        client.levelRenderer.setSectionDirty(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
                    }
                }
            });
        }
        if (MOVING.isEmpty()) owner = null;
    }

    private static void draw(WorldRenderContext context) {
        HingeMotion.finishRedraws();
        if (owner == null || owner != context.world() || context.consumers() == null) return;
        Renderer renderer = OikosClient.meshRenderer();
        var world = context.world();
        var camera = context.camera().getPosition();
        var matrices = context.matrixStack();
        MOVING.forEach((pos, motion) -> {
            if (!world.hasChunkAt(pos) || world.getBlockState(pos) != motion.target
                    || context.frustum() != null && !context.frustum().isVisible(motion.bounds)) return;
            var outside = motion.model instanceof WineRackModel ? pos : pos.relative(
                    motion.model instanceof CabinetModel cabinet ? cabinet.front : openingSide(motion.modelState));
            int light = LevelRenderer.getLightColor(world, world.hasChunkAt(outside) ? outside : pos);
            matrices.pushPose();
            matrices.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            float progress = motion.swing.progress(HingeMotion.now(), context.tickCounter().getGameTimeDeltaPartialTick(false));
            if (motion.model instanceof CabinetModel cabinet) {
                CabinetRenderer.draw(cabinet, pos, motion.target, progress, matrices, context.consumers(), light);
            } else if (motion.model instanceof WineRackModel rack) {
                rack.draw(world, pos, motion.target, progress, matrices, context.consumers(), light);
            } else {
                drawDoor(context, renderer, pos, motion, progress, light);
            }
            matrices.popPose();
        });
    }

    private static void drawDoor(WorldRenderContext context, Renderer renderer, BlockPos pos, Motion motion,
                                     float progress, int light) {
        int mask = BookshelfDoorBlock.frameMask(motion.target, context.world(), pos);
        boolean panel = motion.model instanceof PanelDoorModel;
        if (!panel && (mask & (LEFT | RIGHT)) == 0) return;
        // A reversed legacy cell realigns on closing. Its moving mesh still
        // uses the original open state, so keep the same physical hinge.
        if (motion.target.getValue(FACING) != motion.modelState.getValue(FACING)) mask = reversed(mask);
        Mesh leaf;
        if (motion.model instanceof PanelDoorModel door) {
            if (motion.mask != mask) {
                motion.mask = mask;
                motion.distance = (mask & (LEFT | RIGHT)) == 0 ?
                        PanelDoorModel.distance(context.world(), pos, motion.target) : 0;
                var hinge = pos.relative(motion.target.getValue(FACING).getClockWise(), motion.distance);
                motion.rim = PanelDoorBlock.rim(context.world(), hinge, motion.target,
                        motion.distance == 0 ? mask : motion.distance > 0 ? LEFT : RIGHT);
                motion.depth = PanelDoorBlock.depth(context.world(), pos, motion.target);
                motion.retractRows = motion.distance == 0 ? 0 :
                        PanelDoorModel.retractRows(context.world(), hinge, motion.modelState, mask);
                motion.leaf = door.movingLeaf(context.world(), motion.modelState, pos, mask, motion.rim, motion.depth);
            }
            leaf = motion.leaf;
        } else leaf = motion.leaf((OpenDoorModel) motion.model, renderer, pos, mask);
        var vertices = context.consumers().getBuffer(RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS));
        var matrices = context.matrixStack();
        if (panel) PanelDoorModel.pose(matrices, motion.modelState, mask, progress, motion.distance,
                motion.rim, motion.depth, motion.retractRows);
        else DoorLeaves.pose(matrices, motion.modelState, mask, progress);
        var entry = matrices.last();
        leaf.forEach(q -> {
            for (int i = 0; i < 4; i++) {
                vertices.addVertex(entry.pose(), q.x(i), q.y(i), q.z(i))
                        .setColor(255, 255, 255, 255).setUv(q.u(i), q.v(i))
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                        .setNormal(entry, q.normalX(i), q.normalY(i), q.normalZ(i));
            }
        });
    }
}

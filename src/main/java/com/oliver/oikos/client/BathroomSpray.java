package com.oliver.oikos.client;

import com.oliver.oikos.BathroomBlock;
import com.oliver.oikos.Oikos;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.RenderType;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

import java.util.List;

/** Native 64x coordinates measured from the front of the placed fixture. */
enum BathroomSpray {
    SHOWER(30, 120, 4, 4),
    BATH(108, 47, 32, 6),
    SINK(36, 70, 59, 7),
    TOILET(25, 44, 44, 8),
    BIDET(30, 58, 46, 6);

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Oikos.MOD_ID, "textures/entity/running_water.png");
    final int depth, pool, height, radius;

    BathroomSpray(int depth, int outlet, int pool, int radius) {
        this.depth = depth;
        this.pool = pool;
        this.height = outlet - pool;
        this.radius = radius;
    }

    static BathroomSpray of(BathroomBlock.Fixture fixture) {
        return switch (fixture) {
            case SHOWER -> SHOWER;
            case BATH -> BATH;
            case SINK -> SINK;
            case BIDET -> BIDET;
            case TOILET -> TOILET;
        };
    }

    static void draw(WorldRenderContext context, List<BathroomWater.Source> sources) {
        var mode = Minecraft.getInstance().options.particles().get();
        if (mode == ParticleStatus.MINIMAL || context.consumers() == null) return;
        var eye = context.camera().getPosition();
        float yaw = (float) Math.toRadians(context.camera().getYRot());
        var stack = context.matrixStack();
        var vertices = context.consumers().getBuffer(RenderType.entityTranslucent(TEXTURE));
        for (var source : sources) {
            var p = source.surface();
            if (!source.loaded(context.world())) continue;
            if (context.frustum() != null && !context.frustum().isVisible(
                    new AABB(p, p.add(0, source.height() / 64.0, 0)).inflate(.25))) continue;
            int light = LevelRenderer.getLightColor(context.world(), BlockPos.containing(p));
            stack.pushPose();
            stack.translate(p.x - eye.x, p.y - eye.y, p.z - eye.z);
            stack.scale(1 / 64f, 1 / 64f, 1 / 64f);
            var batch = new Batch(vertices, stack.last(), light, (float) Math.cos(yaw), (float) Math.sin(yaw));
            // All periods divide 240 ticks. Keep the sub-tick fraction in old worlds.
            float time = (context.world().getGameTime() + (source.pos().hashCode() & 255)) % 240 + context.tickCounter().getGameTimeDeltaPartialTick(false);
            source.spray().emit(batch, time, mode == ParticleStatus.DECREASED, source.height());
            stack.popPose();
        }
    }

    // One phase describes an accelerating fall, followed by a short splash at
    // exactly that landing point. No particles outlive the source or its chunk.
    float elevation(float phase) {
        return elevation(phase, height);
    }

    private static float elevation(float phase, int height) {
        return height * (1 - phase) * (1 + .55f * phase);
    }

    void emit(Batch batch, float time, boolean reduced) {
        emit(batch, time, reduced, height);
    }

    void emit(Batch batch, float time, boolean reduced, int distance) {
        if (this == TOILET) {
            float phase = time % 12 / 12;
            batch.ripple(0, 0, radius * (1 - phase), .55f * (1 - phase));
            for (int i = 0; i < (reduced ? 3 : 6); i++) {
                double angle = Math.PI * (2 * phase + i * .72);
                float r = (radius - i) * .8f;
                batch.ripple((float) Math.cos(angle) * r, (float) Math.sin(angle) * r, 1.6f, .72f);
            }
            return;
        }
        if (this == SHOWER) {
            // The 13 paths line up with the centre nozzle and both rings.
            for (int i = 0; i < 13; i += reduced ? 2 : 1) {
                double angle = (i < 8 ? i : 2 * i + 1) * Math.PI / 4;
                float r = i < 8 ? 8 : i < 12 ? 4 : 0;
                float x = (float) Math.cos(angle) * r, z = (float) Math.sin(angle) * r;
                float t = (time + i * 4.57f) % 12;
                fall(batch, x, z, t / 12, distance);
                fall(batch, x, z, ((t + 6) % 12) / 12, distance);
                splash(batch, x, z, t % 6 / 6, angle, reduced);
            }
        } else {
            float phase = time % 5 / 5;
            fall(batch, 0, 0, phase, distance);
            splash(batch, 0, 0, phase, time * .13, reduced);
        }
    }

    private void fall(Batch batch, float x, float z, float phase, int distance) {
        float y = elevation(phase, distance);
        float length = (this == SHOWER ? 6 : 2) * (.6f + phase);
        batch.drop(x, z, Math.max(.1f, y - length), Math.min(distance, y + length),
                this == SHOWER ? .64f : 1.35f, .88f);
    }

    private void splash(Batch batch, float x, float z, float phase, double angle, boolean reduced) {
        float size = radius * (.25f + .75f * phase);
        batch.ripple(x, z, size, .85f * (1 - phase));
        if (reduced) return;
        float y = 11 * phase * (1 - phase);
        float dx = (float) Math.cos(angle) * size * .6f, dz = (float) Math.sin(angle) * size * .6f;
        batch.drop(x + dx, z + dz, y, y + 1.65f, .7f, .7f * (1 - phase));
    }

    // Left sprite: vertical streak facing the viewer. Right sprite: horizontal
    // ring a fraction above the water to prevent z fighting at grazing angles.
    record Batch(VertexConsumer vertices, PoseStack.Pose pose, int light, float rightX, float rightZ) {
        void drop(float x, float z, float bottom, float top, float width, float alpha) {
            float dx = rightX * width, dz = rightZ * width;
            vertex(x - dx, bottom, z - dz, 0, 1, alpha);
            vertex(x - dx, top, z - dz, 0, 0, alpha);
            vertex(x + dx, top, z + dz, .5f, 0, alpha);
            vertex(x + dx, bottom, z + dz, .5f, 1, alpha);
        }

        void ripple(float x, float z, float r, float alpha) {
            vertex(x - r, .3f, z - r, .5f, 0, alpha);
            vertex(x - r, .3f, z + r, .5f, 1, alpha);
            vertex(x + r, .3f, z + r, 1, 1, alpha);
            vertex(x + r, .3f, z - r, 1, 0, alpha);
        }

        private void vertex(float x, float y, float z, float u, float v, float alpha) {
            vertices.addVertex(pose.pose(), x, y, z)
                    .setColor(180, 228, 255, (int) (255 * alpha)).setUv(u, v)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                    .setNormal(pose, 0, 1, 0);
        }
    }
}

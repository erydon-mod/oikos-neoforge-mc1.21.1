package com.oliver.oikos.client;

import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import org.lwjgl.BufferUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.FloatBuffer;
import java.util.function.IntSupplier;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL15.glBindBuffer;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER_BINDING;
import static org.lwjgl.opengl.GL30.GL_RGBA32F;

/** Render-thread storage shared by the linked terrain and entity programs. */
public final class LightGridTexture {
    private static final Logger LOG = LoggerFactory.getLogger(LightGridTexture.class);
    private static final String SAMPLER = "oikosLightGrid";
    private static int texture, width, height, maxRows;

    static int maxRows() {
        RenderSystem.assertOnRenderThread();
        if (maxRows == 0) maxRows = glGetInteger(GL_MAX_TEXTURE_SIZE);
        return maxRows;
    }

    private LightGridTexture() {}

    /** Iris chooses an unreserved unit. Programs without the injected sampler use no units. */
    public static void addSampler(Object holder) {
        try {
            var api = Class.forName("net.irisshaders.iris.gl.sampler.SamplerHolder");
            if (!(boolean) api.getMethod("hasSampler", String.class).invoke(holder, SAMPLER)) return;
            var add = api.getMethod("addDynamicSampler", IntSupplier.class, String[].class);
            if (!(boolean) add.invoke(holder, (IntSupplier) LightGridTexture::id, new String[]{SAMPLER})) {
                LOG.warn("[oikos] Iris did not assign the light grid sampler");
            }
        } catch (ReflectiveOperationException e) {
            LOG.warn("[oikos] Iris light grid sampler unavailable", e);
        }
    }

    static int id() {
        // Iris may resolve samplers before the first per-frame uniform update.
        if (texture == 0) upload(BufferUtils.createFloatBuffer(4), 1, 1);
        return texture;
    }

    /** A tightly packed direct buffer, one RGBA float tuple per texel. Keep the
     * texture name stable even when the first live grid replaces the placeholder. */
    static void upload(FloatBuffer pixels, int w, int h) {
        RenderSystem.assertOnRenderThread();
        if (texture == 0) {
            texture = glGenTextures();
            ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
                TextureUtil.releaseTextureId(texture);
                texture = width = height = maxRows = 0;
            });
        }
        // Temporarily use the active unit without changing it or the renderer's binding cache.
        int binding = glGetInteger(GL_TEXTURE_BINDING_2D);
        int buffer = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        int row = glGetInteger(GL_UNPACK_ROW_LENGTH);
        int x = glGetInteger(GL_UNPACK_SKIP_PIXELS);
        int y = glGetInteger(GL_UNPACK_SKIP_ROWS);
        try {
            if (buffer != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            if (row != 0) glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
            if (x != 0) glPixelStorei(GL_UNPACK_SKIP_PIXELS, 0);
            if (y != 0) glPixelStorei(GL_UNPACK_SKIP_ROWS, 0);
            glBindTexture(GL_TEXTURE_2D, texture);
            if (width == 0) {
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            }
            if (width == w && height == h) {
                glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w, h, GL_RGBA, GL_FLOAT, pixels);
            } else {
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, w, h, 0, GL_RGBA, GL_FLOAT, pixels);
                width = w;
                height = h;
            }
        } finally {
            glBindTexture(GL_TEXTURE_2D, binding);
            if (buffer != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, buffer);
            if (row != 0) glPixelStorei(GL_UNPACK_ROW_LENGTH, row);
            if (x != 0) glPixelStorei(GL_UNPACK_SKIP_PIXELS, x);
            if (y != 0) glPixelStorei(GL_UNPACK_SKIP_ROWS, y);
        }
    }
}

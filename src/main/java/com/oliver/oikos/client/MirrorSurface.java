package com.oliver.oikos.client;

import com.mojang.blaze3d.platform.TextureUtil;
import com.oliver.oikos.MirrorBlock;
import com.oliver.oikos.PanellingBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import static org.lwjgl.opengl.GL32C.*;

/**
 * Single private colour/depth target. Do not change the game's framebuffer, GL caches,
 * projection or camera. The terrain pass reads only the finished colour attachment.
 */
final class MirrorSurface implements AutoCloseable {
    private static final int SIZE = 768;
    private int framebuffer, depth, program, vao, vbo, indices, count;
    int texture;
    private java.nio.ByteBuffer vertices;
    private Vec3 centre, lastEye;
    private Direction front;
    private float span;
    private int lastLight, lastIntensity;
    private boolean candles;
    private long lastFlame;

    // The eye is reflected behind the plane at -distance. Project through the aperture
    // centred on the plate. The near plane IS the mirror, so no geometry behind it can leak in.
    private static final String VERTEX = """
            #version 150
            in vec3 position;
            in vec2 uv;
            in vec4 tint;
            in vec4 face;
            uniform vec3 eye;
            uniform vec3 front;
            uniform float span;
            out vec2 coord;
            out vec3 point;
            flat out vec4 surface;
            flat out vec3 normal;
            flat out vec2 light;
            void main() {
                float distanceToEye = dot(eye, front);
                float depth = dot(position, front);
                vec3 hit = eye * depth + position * distanceToEye;
                vec2 aperture = front.x == 0.0 ? hit.xy : hit.zy;
                gl_Position = vec4(2.0 * aperture / span, depth - distanceToEye, depth + distanceToEye);
                coord = uv;
                point = position - eye;
                normal = face.xyz;
                float packedLight = mod(face.w + 256.0, 256.0);
                light = vec2(floor(packedLight / 16.0), mod(packedLight, 16.0)) / 15.0;
                surface = tint;
            }
            """;

    private static String fragment() {
        return """
                #version 150
                in vec2 coord;
                in vec3 point;
                flat in vec4 surface;
                flat in vec3 normal;
                flat in vec2 light;
                uniform sampler2D atlas;
                uniform float daylight;
                out vec4 result;
                """ + PictureLightShader.WASH.replace("OIKOS_DIRECTIONAL", "6.0").replace("OIKOS_WAX", "false") + """
                void main() {
                    vec4 texel = texture(atlas, coord);
                    if (texel.a < 0.5) discard;
                    vec3 base = texel.rgb * surface.rgb;
                    float sky = light.x * light.x * daylight;
                    float block = light.y * light.y;
                    float shade = 0.83 + 0.17 * normal.y - 0.08 * abs(normal.x);
                    vec3 ambient = (vec3(0.075, 0.085, 0.11) + sky * vec3(0.9, 0.93, 1.0)
                            + block * vec3(1.1, 0.8, 0.56)) * shade;
                    float wash = oikosLightAt(point, normal, normal);
                    vec3 lit = base * (ambient + sqrt(wash) * vec3(1.0, 0.76, 0.5));
                    result = vec4(mix(lit, base * 1.5, surface.a), 1.0);
                }
                """;
    }

    private static int shader(int type, String source) {
        int id = glCreateShader(type);
        glShaderSource(id, source);
        glCompileShader(id);
        if (glGetShaderi(id, GL_COMPILE_STATUS) == GL_FALSE) {
            String info = glGetShaderInfoLog(id);
            glDeleteShader(id);
            throw new IllegalStateException(info);
        }
        return id;
    }

    private void create() {
        program = glCreateProgram();
        int vertex = shader(GL_VERTEX_SHADER, VERTEX);
        glAttachShader(program, vertex);
        glDeleteShader(vertex);
        int fragment = shader(GL_FRAGMENT_SHADER, fragment());
        glAttachShader(program, fragment);
        glDeleteShader(fragment);
        String[] names = {"position", "uv", "tint", "face"};
        for (int i = 0; i < names.length; i++) glBindAttribLocation(program, i, names[i]);
        glLinkProgram(program);
        if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) {
            throw new IllegalStateException(glGetProgramInfoLog(program));
        }
        vao = glGenVertexArrays();
        vbo = glGenBuffers();
        indices = glGenBuffers();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, indices);
        var index = MemoryUtil.memAllocInt(MirrorMesh.LIMIT * 6);
        try {
            for (int n = 0; n < MirrorMesh.LIMIT * 4; n += 4) {
                index.put(n).put(n + 1).put(n + 2).put(n + 2).put(n + 3).put(n);
            }
            glBufferData(GL_ELEMENT_ARRAY_BUFFER, index.flip(), GL_STATIC_DRAW);
        } finally {
            MemoryUtil.memFree(index);
        }
        for (int i = 0; i < 4; i++) glEnableVertexAttribArray(i);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, MirrorMesh.STRIDE, 0);
        glVertexAttribPointer(1, 2, GL_FLOAT, false, MirrorMesh.STRIDE, 12);
        glVertexAttribPointer(2, 4, GL_UNSIGNED_BYTE, true, MirrorMesh.STRIDE, 20);
        glVertexAttribPointer(3, 4, GL_BYTE, false, MirrorMesh.STRIDE, 24);

        int binding = glGetInteger(GL_TEXTURE_BINDING_2D);
        int draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int render = glGetInteger(GL_RENDERBUFFER_BINDING);
        int unpack = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        try {
            texture = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, texture);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, SIZE, SIZE, 0, GL_RGBA, GL_HALF_FLOAT, 0L);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            depth = glGenRenderbuffers();
            glBindRenderbuffer(GL_RENDERBUFFER, depth);
            glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, SIZE, SIZE);
            framebuffer = glGenFramebuffers();
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
            glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
            glFramebufferRenderbuffer(GL_DRAW_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depth);
            if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
                throw new IllegalStateException("Incomplete reflection framebuffer");
            }
        } finally {
            glBindTexture(GL_TEXTURE_2D, binding);
            glBindRenderbuffer(GL_RENDERBUFFER, render);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpack);
        }
    }

    boolean covers(Vec3 point, Direction facing) {
        if (front != facing) return false;
        Vec3 offset = point.subtract(centre);
        return Math.abs(offset.dot(Vec3.atLowerCornerOf(front.getNormal()))) < .001
                && Math.max(Math.abs(offset.y), Math.max(Math.abs(offset.x), Math.abs(offset.z))) < span * .5f;
    }

    void bake(ClientLevel world, BlockPos anchor, Vec3 point, Direction facing) {
        // Use the available pixels on the actual mirror. All collinear plates in the
        // neighbourhood, including a second vanity, get the same continuous projection.
        int left = 0, right = 0, bottom = 0, top = 0;
        Direction across = facing.getStepX() == 0 ? Direction.EAST : Direction.SOUTH;
        int inset = PanellingBlock.insetEighths(world, anchor, facing);
        for (int h = -3; h <= 3; h++) for (int v = -3; v <= 3; v++) {
            var tile = anchor.relative(across, h).above(v);
            if (!world.hasChunkAt(tile) || !world.hasChunkAt(tile.relative(facing.getOpposite()))) continue;
            var state = world.getBlockState(tile);
            if (!(state.getBlock() instanceof MirrorBlock) || state.getValue(MirrorBlock.FACING) != facing
                    || PanellingBlock.insetEighths(world, tile, facing) != inset) continue;
            left = Math.min(h, left);
            right = Math.max(h, right);
            bottom = Math.min(v, bottom);
            top = Math.max(v, top);
        }
        span = Math.max(right - left, top - bottom) + 1.01f;
        centre = point.relative(across, (left + right) * .5).add(0, (bottom + top) * .5, 0);
        front = facing;
        lastEye = null;
        if (vertices == null) vertices = MemoryUtil.memAlloc(MirrorMesh.STRIDE * 4 * MirrorMesh.LIMIT);
        vertices.clear();
        int array = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        int buffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        try {
            var mesh = new MirrorMesh(world, vertices, centre);
            mesh.collect(anchor, front);
            candles = mesh.candles;
            count = vertices.position() / (4 * MirrorMesh.STRIDE) * 6;
            if (program == 0) create();
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glBufferData(GL_ARRAY_BUFFER, vertices.flip(), GL_STATIC_DRAW);
        } finally {
            glBindVertexArray(array);
            glBindBuffer(GL_ARRAY_BUFFER, buffer);
        }
    }

    // World.getAmbientDarkness() is server-maintained and can stay zero on a client at midnight.
    static float daylight(float angle, float rain) {
        float sun = (float) Math.cos(angle * 2 * Math.PI);
        return Math.max(.055f, Math.min(1, sun * 1.5f + .26f)) * (1 - .48f * rain);
    }

    Vector4f render(ClientLevel world, Vec3 camera) {
        if (count == 0) return new Vector4f();
        var eye = camera.subtract(centre);
        int ambient = Math.round(daylight(world.getTimeOfDay(1f), world.getRainLevel(1f)) * 64);
        // Candle flicker only changes atlas pixels. Keep the VBO, refresh at most 5 times
        // per second for that animation when the player is standing still.
        long flame = candles ? world.getGameTime() / 4 : 0;
        if (lastEye == null || lastEye.distanceToSqr(eye) > .000001 || ambient != lastLight
                || lastIntensity != PictureLighting.intensity || lastFlame != flame) {
            draw(eye, ambient / 64f);
            lastFlame = flame;
            lastEye = eye;
            lastLight = ambient;
            lastIntensity = PictureLighting.intensity;
        }
        return new Vector4f((float) -eye.x, (float) -eye.y, (float) -eye.z,
                front.getStepX() == 0 ? span : -span);
    }

    private void draw(Vec3 eye, float daylight) {
        var view = PictureLighting.view();
        int grid = LightGridTexture.id();
        int blocks = Minecraft.getInstance().getTextureManager().getTexture(InventoryMenu.BLOCK_ATLAS).getId();
        int unit = glGetInteger(GL_ACTIVE_TEXTURE);
        glActiveTexture(GL_TEXTURE0);
        int zero = glGetInteger(GL_TEXTURE_BINDING_2D);
        glActiveTexture(GL_TEXTURE1);
        int one = glGetInteger(GL_TEXTURE_BINDING_2D);
        int target = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int shader = glGetInteger(GL_CURRENT_PROGRAM);
        int array = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        int func = glGetInteger(GL_DEPTH_FUNC);
        boolean write = glGetBoolean(GL_DEPTH_WRITEMASK);
        boolean depthTest = glIsEnabled(GL_DEPTH_TEST);
        boolean cull = glIsEnabled(GL_CULL_FACE);
        boolean blend = glIsEnabled(GL_BLEND);
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        try (var stack = MemoryStack.stackPush()) {
            var viewport = stack.mallocInt(4);
            var channels = stack.malloc(4);
            glGetIntegerv(GL_VIEWPORT, viewport);
            glGetBooleanv(GL_COLOR_WRITEMASK, channels);
            try {
                glBindTexture(GL_TEXTURE_2D, grid);
                glActiveTexture(GL_TEXTURE0);
                glBindTexture(GL_TEXTURE_2D, blocks);
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
                glViewport(0, 0, SIZE, SIZE);
                glDisable(GL_CULL_FACE);
                glDisable(GL_BLEND);
                glDisable(GL_SCISSOR_TEST);
                glEnable(GL_DEPTH_TEST);
                glDepthFunc(GL_LESS);
                glDepthMask(true);
                glColorMask(true, true, true, true);
                glClearBufferfv(GL_COLOR, 0, stack.floats(0, 0, 0, 0));
                glClearBufferfv(GL_DEPTH, 0, stack.floats(1, 0, 0, 0));
                glUseProgram(program);
                glUniform1i(location("atlas"), 0);
                glUniform1i(location("oikosLightGrid"), 1);
                glUniform4f(location("oikosLightView"), view.x, view.y, view.z, view.w);
                var flicker = PictureLighting.flicker();
                glUniform4f(location("oikosCandleChange"), flicker.x, flicker.y, flicker.z, flicker.w);
                glUniform1f(location("oikosIntensity"), PictureLighting.intensity * .01f);
                glUniform3f(location("eye"), (float) eye.x, (float) eye.y, (float) eye.z);
                glUniform3f(location("front"), front.getStepX(), 0, front.getStepZ());
                glUniform1f(location("daylight"), daylight);
                glUniform1f(location("span"), span);
                glBindVertexArray(vao);
                glDrawElements(GL_TRIANGLES, count, GL_UNSIGNED_INT, 0L);
            } finally {
                glBindVertexArray(array);
                glUseProgram(shader);
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, target);
                glViewport(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));
                glColorMask(channels.get(0) != 0, channels.get(1) != 0, channels.get(2) != 0, channels.get(3) != 0);
                glDepthMask(write);
                glDepthFunc(func);
                if (!depthTest) glDisable(GL_DEPTH_TEST);
                if (cull) glEnable(GL_CULL_FACE);
                if (blend) glEnable(GL_BLEND);
                if (scissor) glEnable(GL_SCISSOR_TEST);
                glActiveTexture(GL_TEXTURE1);
                glBindTexture(GL_TEXTURE_2D, one);
                glActiveTexture(GL_TEXTURE0);
                glBindTexture(GL_TEXTURE_2D, zero);
                glActiveTexture(unit);
            }
        }
    }

    private int location(String name) { return glGetUniformLocation(program, name); }

    @Override
    public void close() {
        if (vertices != null) MemoryUtil.memFree(vertices);
        if (framebuffer != 0) glDeleteFramebuffers(framebuffer);
        if (texture != 0) TextureUtil.releaseTextureId(texture);
        if (depth != 0) glDeleteRenderbuffers(depth);
        if (program != 0) glDeleteProgram(program);
        if (vao != 0) glDeleteVertexArrays(vao);
        if (vbo != 0) glDeleteBuffers(vbo);
        if (indices != 0) glDeleteBuffers(indices);
    }
}

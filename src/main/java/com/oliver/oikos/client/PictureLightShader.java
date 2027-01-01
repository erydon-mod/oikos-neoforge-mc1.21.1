package com.oliver.oikos.client;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.joml.Vector4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/** Optional Iris 1.8.8+mc1.21.1 integration. No pack edits, compute shaders or block-ID aliases. */
public final class PictureLightShader {
    private static final Logger LOG = LoggerFactory.getLogger(PictureLightShader.class);
    private static final Set<String> PASSES = Set.of("gbuffers_terrain", "gbuffers_terrain_cutout",
            "gbuffers_entities", "gbuffers_entities_translucent", "gbuffers_block", "gbuffers_block_translucent");
    private static final Pattern FUNCTION = Pattern.compile("(?m)^[ \\t]*void\\s+DoLighting\\s*\\(([^;{}]+)\\)\\s*\\{");
    private static final Pattern LIGHT = Pattern.compile("(?m)^[ \\t]*blockLighting\\s*\\*=\\s*(?:XLIGHT_I|[0-9.]+)\\s*;");
    private static final Pattern RESULT = Pattern.compile("vec3\\s+finalDiffuse\\s*=[^;]*\\bblockLighting\\b[^;]*;");
    private static final Pattern RESERVED = Pattern.compile(
            "oikos(?:LightGrid|LightAt|WaxBounds|CandleChange|Intensity|Fetch|WineStrip|PictureWash|Blocked|Slabs|WallCandle|CandleFade|CandleResponse)");
    private static final java.util.concurrent.atomic.AtomicBoolean REPORTED = new java.util.concurrent.atomic.AtomicBoolean();
    private static final String NAME = "oikosLightView";
    static final String WASH = load("picture_light");
    private static final String WAX = "oikosWaxBounds";
    private static volatile Vector4f waxBounds = new Vector4f();

    // Atlas packing can change on resource reload. Use the actual wax sprite,
    // never the colour of a fragment or the block ID of a whole metal fitting.
    static void wax(TextureAtlasSprite sprite) {
        waxBounds = new Vector4f(sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1());
    }

    private PictureLightShader() {}

    static String load(String name) {
        try (var stream = PictureLightShader.class.getResourceAsStream("/assets/oikos/shaders/" + name + ".glsl")) {
            if (stream != null) return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.warn("[oikos] Cannot load {} shader", name, e);
        }
        return "";
    }

    // Iris has expanded #defines before ProgramSet receives the fragment text.
    private static int directionalSetting(Object programs) {
        if (programs == null) return 0;
        try {
            Object pack = programs.getClass().getMethod("getPack").invoke(programs);
            Object options = pack.getClass().getMethod("getShaderPackOptions").invoke(pack);
            Object values = options.getClass().getMethod("getOptionValues").invoke(options);
            Class<?> api = Class.forName("net.irisshaders.iris.shaderpack.option.values.OptionValues");
            String value = (String) api.getMethod("getStringValueOrDefault", String.class)
                    .invoke(values, "DIRECTIONAL_BLOCKLIGHT");
            return Math.max(0, Math.min(11, Integer.parseInt(value)));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    public static boolean conflict(String fragment) {
        return fragment != null && (fragment.contains("voxelBlockLighting")
                || fragment.contains("readSurfaceVoxelBlocklight") || RESERVED.matcher(fragment).find());
    }

    public static String adapt(String pass, String fragment, Object programs) {
        if (pass == null || fragment == null || !PASSES.contains(pass) || WASH.isEmpty() || fragment.contains(NAME)
                || !fragment.contains("lightmapXM") || !fragment.contains("blocklightCol")) return fragment;
        var function = FUNCTION.matcher(fragment);
        var result = RESULT.matcher(fragment);
        if (!function.find() || !function.group(1).contains("worldGeoNormal") || !function.group(1).contains("playerPos")
                || !result.find(function.end())) return fragment;
        // A held-light pass can scale blockLighting earlier. Only the last
        // multiplier before finalDiffuse controls global blocklight intensity.
        var point = LIGHT.matcher(fragment).region(function.end(), result.start());
        boolean mapped = function.group(1).contains("vec3 normalM") && fragment.contains("gbufferModelViewInverse");
        int declaration = function.start(), addition = -1;
        while (point.find()) addition = point.start();
        if (addition < 0 || function.find() || result.find()) return fragment;

        // Rethinking Voxels has the same multiplier after merging voxel light and emission.
        if (conflict(fragment)) {
            if (REPORTED.compareAndSet(false, true))
                LOG.info("[oikos] Keeping native lighting (voxel lighting or light grid conflict)");
            return fragment;
        }
        int directional = directionalSetting(programs);
        String helper = WASH.replace("OIKOS_DIRECTIONAL", directional + ".0") + "\n";
        if (pass.startsWith("gbuffers_terrain") && fragment.contains("vec2 texCoord;")) {
            helper = "uniform vec4 " + WAX + ";\n" + helper.replace("OIKOS_WAX",
                    "all(greaterThan(texCoord, oikosWaxBounds.xy)) && all(lessThan(texCoord, oikosWaxBounds.zw))");
        } else {
            helper = helper.replace("OIKOS_WAX", "false");
        }
        // Complementary has already sampled the normal map and applied its
        // strength. Rotate the resulting view-space direction without translation.
        String detail = mapped ? "mat3(gbufferModelViewInverse) * normalM" : "worldGeoNormal";
        String calls = "    blockLighting += vec3(1.0, 0.59, 0.25) * oikosLightAt(playerPos, worldGeoNormal, "
                + detail + ");\n";
        if (pass.equals("gbuffers_terrain")) {
            LOG.info("[oikos] Picture light wash enabled, directional blocklight = {}", directional);
        }
        return fragment.substring(0, declaration) + helper + fragment.substring(declaration, addition)
                + calls + fragment.substring(addition);
    }

    // Resolve the optional interface once per pipeline. Iris tracks and uploads the
    // view offset itself, using the same frame timing as its own camera uniforms.
    public static void addUniforms(Object holder) {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.gl.uniform.UniformHolder");
            Class<?> frequency = Class.forName("net.irisshaders.iris.gl.uniform.UniformUpdateFrequency");
            Object frame = frequency.getField("PER_FRAME").get(null);
            var vector = api.getMethod("uniform4f", frequency, String.class, Supplier.class);
            Supplier<Vector4f> view = PictureLighting::view;
            vector.invoke(holder, frame, NAME, view);
            vector.invoke(holder, frame, "oikosCandleChange", (Supplier<Vector4f>) PictureLighting::flicker);
            vector.invoke(holder, frame, WAX, (Supplier<Vector4f>) () -> waxBounds);
            vector.invoke(holder, frame, "oikosMirrorPlane", (Supplier<Vector4f>) MirrorScene::plane);
            vector.invoke(holder, frame, MirrorShader.UNIFORM, (Supplier<Vector4f>) MirrorShader::bounds);
            vector.invoke(holder, frame, MirrorShader.GLASS_UNIFORM, (Supplier<Vector4f>) MirrorShader::glassBounds);
            var scalar = api.getMethod("uniform1f", frequency, String.class, DoubleSupplier.class);
            scalar.invoke(holder, frame, "oikosIntensity", (DoubleSupplier) () -> PictureLighting.intensity * .01f);
            ShotSilk.uniforms(vector, holder, frame);
            LOG.debug("[oikos] Picture light uniforms registered");
        } catch (ReflectiveOperationException e) {
            LOG.warn("[oikos] Iris picture light uniforms unavailable", e);
        }
    }
}

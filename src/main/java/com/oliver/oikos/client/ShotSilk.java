package com.oliver.oikos.client;

import com.oliver.oikos.SilkColour;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector4f;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/** Resolve the two yarns once per vertex. Only silk fragments evaluate the lobes. */
public final class ShotSilk {
    private static final String NAME = "oikosSilk";
    private static final String VERTEX = "flat out vec2 midCoord;";
    private static final String MID = "midCoord = (gl_TextureMatrix[0] * mc_midTexCoord).st;";
    private static final String FRAGMENT = "flat in vec2 midCoord;";
    private static final Pattern LIGHTING = Pattern.compile("void\\s+DoLighting\\s*\\(([^{};]+)\\)\\s*\\{");
    private static final Pattern DIFFUSE = Pattern.compile("color\\.rgb\\s*\\*=\\s*finalDiffuse\\s*;");
    private static final Pattern HIGHLIGHT = Pattern.compile("color\\.rgb\\s*\\+=\\s*lightHighlight\\s*;");
    private static final String RESPONSE = PictureLightShader.load("shot_silk");
    private static final Swatch[] SWATCHES = new Swatch[2 * SilkColour.values().length];
    private static volatile Vector4f extent = new Vector4f();

    static {
        for (SilkColour colour : SilkColour.values()) {
            for (int i = 0; i < 2; i++) {
                int index = 2 * colour.ordinal() + i;
                SWATCHES[index] = new Swatch(index, colour, i == 1);
            }
        }
    }

    private ShotSilk() {}

    private static final class Swatch implements Supplier<Vector4f> {
        final String uniform;
        final ResourceLocation texture;
        final String yarn;
        volatile Vector4f bounds = new Vector4f();

        Swatch(int index, SilkColour colour, boolean border) {
            uniform = NAME + "Bounds" + index;
            texture = ResourceLocation.fromNamespaceAndPath("oikos", "block/" + colour.path(border));
            int tint = colour.weftTint();
            int rgb = colour.dye(border);
            double power = .025 + .139 * (linear(rgb >> 16) + linear(rgb >> 8) + linear(rgb)) / 3;
            yarn = String.format(Locale.ROOT, "vec4(%.7f, %.7f, %.7f, %.7f)",
                    linear(tint >> 16), linear(tint >> 8), linear(tint), power);
        }

        @Override public Vector4f get() { return bounds; }
    }

    private static double linear(int channel) {
        double x = (channel & 255) / 255.0;
        return x <= .04045 ? x / 12.92 : Math.pow((x + .055) / 1.055, 2.4);
    }

    // A reload can move or remove any tile. The missing sprite is never a silk.
    static synchronized void register(SilkColour colour, boolean border, TextureAtlasSprite sprite) {
        var swatch = SWATCHES[colour.ordinal() * 2 + (border ? 1 : 0)];
        swatch.bounds = sprite != null && swatch.texture.equals(sprite.contents().name())
                ? new Vector4f(sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1())
                : new Vector4f();
        Vector4f all = new Vector4f(1, 1, 0, 0);
        for (var entry : SWATCHES) {
            Vector4f b = entry.bounds;
            if (b.z > b.x && b.w > b.y) {
                all.x = Math.min(all.x, b.x);
                all.y = Math.min(all.y, b.y);
                all.z = Math.max(all.z, b.z);
                all.w = Math.max(all.w, b.w);
            }
        }
        extent = all;
    }

    static void uniforms(Method uniform, Object holder, Object frame) throws ReflectiveOperationException {
        uniform.invoke(holder, frame, NAME + "Extent", (Supplier<Vector4f>) () -> extent);
        for (var entry : SWATCHES) uniform.invoke(holder, frame, entry.uniform, entry);
    }

    public record Pair(String vertex, String fragment) {}

    // Reject unfamiliar input as a pair. A single patched stage would fail at link time.
    public static Pair adapt(String pass, String vertex, String fragment) {
        if (!("gbuffers_terrain".equals(pass) || "gbuffers_terrain_cutout".equals(pass))
                || vertex == null || fragment == null || RESPONSE.isEmpty()
                || fragment.contains("voxelBlockLighting") || fragment.contains("readSurfaceVoxelBlocklight")
                || vertex.contains(NAME) || fragment.contains(NAME)
                || !unique(vertex, VERTEX) || !unique(vertex, MID) || !unique(fragment, FRAGMENT)
                || !fragment.contains("gbufferModelViewInverse") || !fragment.contains("cameraPosition")
                || !fragment.contains("vec3 lightVec") || !fragment.contains("lightmapXM")) return null;
        var lighting = LIGHTING.matcher(fragment);
        var diffuse = DIFFUSE.matcher(fragment);
        var highlight = HIGHLIGHT.matcher(fragment);
        if (!lighting.find() || !diffuse.find() || !highlight.find()
                || !lighting.group(1).contains("vec3 normalM")
                || !lighting.group(1).contains("vec3 playerPos")
                || !lighting.group(1).contains("vec3 shadowMult")
                || !lighting.group(1).contains("inout vec4 color")
                || lighting.end() >= diffuse.start() || diffuse.end() > highlight.start()) return null;
        int declaration = lighting.start(), injection = diffuse.start();
        String beforeDiffuse = fragment.substring(lighting.end(), injection);
        if (!beforeDiffuse.contains("vec3 finalDiffuse") || !beforeDiffuse.contains("vec3 lightHighlight")
                || lighting.find() || diffuse.find() || highlight.find()) return null;

        StringBuilder uniforms = new StringBuilder("flat out vec4 oikosSilk;\nuniform vec4 oikosSilkExtent;\n");
        StringBuilder select = new StringBuilder("""
                oikosSilk = vec4(0.0);
                if (oikosSilkInside(midCoord, oikosSilkExtent)) {
                """);
        for (var swatch : SWATCHES) {
            uniforms.append("uniform vec4 ").append(swatch.uniform).append(";\n");
            select.append("    if (oikosSilkInside(midCoord, ").append(swatch.uniform)
                    .append(")) oikosSilk = ").append(swatch.yarn).append(";\n");
        }
        uniforms.append("""
                bool oikosSilkInside(vec2 pointUV, vec4 tile) {
                    return all(greaterThan(pointUV, tile.xy)) && all(lessThan(pointUV, tile.zw));
                }
                """);
        String v = vertex.replace(VERTEX, VERTEX + "\n" + uniforms)
                .replace(MID, MID + "\n" + select + "}\n");
        String f = fragment.substring(0, declaration) + RESPONSE + "\n"
                + fragment.substring(declaration, injection) + """
                    if (oikosSilk.w > 0.0) {
                        mat3 oikosSilkWorld = mat3(gbufferModelViewInverse);
                        lightHighlight = oikosSilkLight(color.rgb, playerPos, oikosSilkWorld * normalM,
                            oikosSilkWorld * lightVec, shadowMult, finalDiffuse);
                    }
                """ + fragment.substring(injection);
        return new Pair(v, f);
    }

    private static boolean unique(String text, String key) {
        return text.contains(key) && text.indexOf(key) == text.lastIndexOf(key);
    }
}

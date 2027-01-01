package com.oliver.oikos.client;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector4f;
import org.slf4j.LoggerFactory;

import java.util.regex.Pattern;

/** Select ERYDON's Silver Gloss and crystal glazing responses by atlas sprite. */
public final class MirrorShader {
    static final String GLASS_UNIFORM = "oikosGlassBounds";
    private static final ResourceLocation GLASS = ResourceLocation.fromNamespaceAndPath("oikos", "block/wine/glass");
    private static volatile Vector4f glassBounds = new Vector4f();
    static final String UNIFORM = "oikosSilverBounds";
    private static final ResourceLocation SILVER = ResourceLocation.fromNamespaceAndPath("oikos", "block/bedroom/silver");
    private static final Pattern MATERIAL = Pattern.compile(
            "(?m)^[ \\t]*mat\\s*=\\s*int\\s*\\(\\s*mc_Entity\\.x\\s*\\+\\s*0\\.5f?\\s*\\)\\s*;");
    private static final Pattern COATING = Pattern.compile(
            "materialMask\\s*=\\s*OSIEBCA\\s*\\*\\s*\\(\\s*mat\\s*==\\s*12061\\s*\\?\\s*245\\.0f?\\s*:\\s*242\\.0f?\\s*\\)\\s*;");
    private static final String MIDPOINT = "flat in vec2 midCoord;";
    private static final String ALPHA = "float erydonMetalPacked = 1.0;";
    private static final String OUTPUT =
            "gl_FragData[1] = vec4(smoothnessD, materialMask, skyLightFactor, erydonMetalPacked);";
    private static final String FETCH = "vec4 texture6 = texelFetch(colortex6, texelCoord, 0);";
    private static final String SILVER_RESPONSE =
            "fresnelM = min(0.99, max(pow3(fresnel) * 0.85 + 0.15, 0.9) * smoothnessD);";
    private static final String SILVER_BLEND = "erydonMetalBlend = vec2(-1.0, 0.0);";
    // ERYDON stores conductor data only on masks 243/244. On 245 the RGBA16
    // alpha is normally 1.0. A nearest fetch preserves this tag to half a step.
    private static final String PANE = "abs(texture6.a - 0.375) < 0.00001";
    private static final String SHADE = "vec4 getShadedReflection(ivec3 voxelPos,";
    private static final String ATLAS = "vec4 color = texture2DLod(textureAtlas, textureCoord, lod) * vec4(faceData.glColor, 1.0);";
    private static final String OCCLUSION = "float AO = getVoxelSpaceAO(voxelPos, ivec3(normal), localTexCoord);";
    private static final String LIGHTING = "lighting = lighting * AO * directionalShading + emission * 0.8;";
    private static final String OPAQUE = "bool opaqueSurface = z0 == z1;";
    private static final String REF_NORMAL = "vec3 refNormal = normalM;";
    private static volatile Vector4f bounds = new Vector4f();

    private MirrorShader() {}

    // A reload can move or remove the sprite. Never coat the missing-texture atlas entry.
    static void silver(TextureAtlasSprite sprite) {
        bounds = spriteBounds(sprite, SILVER);
    }

    static void glass(TextureAtlasSprite sprite) {
        glassBounds = spriteBounds(sprite, GLASS);
    }

    static Vector4f glassBounds() {
        return glassBounds;
    }

    private static Vector4f spriteBounds(TextureAtlasSprite sprite, ResourceLocation expected) {
        return expected.equals(sprite.contents().name())
                ? new Vector4f(sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1())
                : new Vector4f();
    }

    static Vector4f bounds() {
        return bounds;
    }

    // Test the quad midpoint before CTM/POM adjusts it. The flat material varying
    // reaches both ERYDON's conductor exclusion and the mask-245 reflection branch.
    public static String adaptVertex(String pass, String vertex, String fragment) {
        if ("gbuffers_water".equals(pass)) return glazing(vertex, fragment);
        if (!("gbuffers_terrain".equals(pass) || "gbuffers_terrain_cutout".equals(pass))
                || vertex == null || fragment == null || vertex.contains(UNIFORM)
                || !COATING.matcher(fragment).find()) return vertex;
        int declaration = vertex.indexOf("flat out int mat;");
        int midpoint = vertex.indexOf("midCoord = (gl_TextureMatrix[0] * mc_midTexCoord).st;");
        var material = MATERIAL.matcher(vertex);
        if (declaration < 0 || midpoint < declaration || !material.find() || midpoint > material.start()) return vertex;
        int insertion = material.end();
        if (material.find()) return vertex;

        if ("gbuffers_terrain".equals(pass)) {
            LoggerFactory.getLogger(MirrorShader.class).info("[oikos] Mirrors use ERYDON Silver Gloss");
        }
        return vertex.substring(0, declaration) + "uniform vec4 " + UNIFORM + ";\n"
                + vertex.substring(declaration, insertion) + """

                    if (all(greaterThan(midCoord, oikosSilverBounds.xy))
                            && all(lessThan(midCoord, oikosSilverBounds.zw))) mat = 12061;
                """ + vertex.substring(insertion);
    }

    // Only when ERYDON has enabled its crystal-glazing branch. In the water
    // program midCoord can be local or conditional, so read the quad midpoint
    // directly. Opaque frames and other translucent blocks retain their IDs.
    private static String glazing(String vertex, String fragment) {
        if (vertex == null || fragment == null || vertex.contains(GLASS_UNIFORM)
                || !fragment.contains("mat == 12057") || !fragment.contains("float erydonGlazingReflection")
                || !ordered(vertex, "flat out int mat;", "attribute vec4 mc_midTexCoord;")) return vertex;
        var match = MATERIAL.matcher(vertex);
        if (!match.find() || match.start() < vertex.indexOf("attribute vec4 mc_midTexCoord;")) return vertex;
        int end = match.end();
        if (match.find()) return vertex;
        LoggerFactory.getLogger(MirrorShader.class).info("[oikos] Wine racks use ERYDON crystal glazing");
        return vertex.substring(0, end).replace("flat out int mat;", "uniform vec4 " + GLASS_UNIFORM
                + ";\nflat out int mat;") + """

                    vec2 oikosGlassMid = (gl_TextureMatrix[0] * mc_midTexCoord).st;
                    if (all(greaterThan(oikosGlassMid, oikosGlassBounds.xy))
                            && all(lessThan(oikosGlassMid, oikosGlassBounds.zw))) mat = 12057;
                """ + vertex.substring(end);
    }

    public static String adaptFragment(String pass, String source) {
        if (pass == null || source == null) return source;
        return switch (pass) {
            case "gbuffers_terrain", "gbuffers_terrain_cutout" -> projectRoom(tagPane(source));
            case "deferred1" -> {
                // CU rejects an exact 1 after sqrt and SNORM8 storage. Keep the
                // Silver Gloss ceiling, fog attenuation and all ordinary covers.
                if (!silverBranch(source, "materialMaskInt", SILVER_RESPONSE)) yield source;
                yield source.replace(SILVER_RESPONSE, "if (" + PANE + ") fresnelM = 0.99; else " + SILVER_RESPONSE);
            }
            case "composite" -> reflectedFaces(source);
            case "composite1" -> {
                // centerCol already includes CU's temporal reprojection. Keep
                // that trace instead of blurring it across a 5x5 neighbourhood.
                if (!ordered(source, "vec4 sampleBlurFilteredReflection(vec4 centerCol,", FETCH)
                        || !silverBranch(source, "erydonBlendMask", SILVER_BLEND)) yield source;
                // CU still carries encoded colour here. Lift the darkest hits
                // and give a miss a faint silver floor. Leave highlights and
                // the depth stored in alpha alone. No neighbouring reads.
                yield source.replace(SILVER_BLEND, SILVER_BLEND + """

                            if (%s) {
                                vec3 pane = max(centerCol.rgb, vec3(0.0));
                                float peak = max(pane.r, max(pane.g, pane.b));
                                float shade = max(0.0, 1.0 - peak / 0.75);
                                return vec4(pane + shade * shade * (1.5 * pane + vec3(0.055)), centerCol.a);
                            }
                        """.formatted(PANE));
            }
            default -> source;
        };
    }

    // A per-fragment flag reaches CU's nested world-space trace without
    // changing its call graph, reflection history or any global settings.
    private static String reflectedFaces(String source) {
        if (source.contains("oikosSilverRay") || !ordered(source,
                SHADE, "vec2 textureRadVec2 = faceData.textureBounds.z *",
                "vec2 textureCoord = faceData.textureBounds.xy + 2.0 * textureRadVec2 * localTexCoord;",
                "float texelsPerBlock = 2.0 * textureRadVec2.x * textureSizeAtlas.x;",
                "float lod = log2(2.0 * virtualDist * texelsPerBlock /", ATLAS,
                "faceData.lightmap = pow2(pow2(faceData.lightmap));", OCCLUSION,
                "vec3 playerPosM = mix(centerPlayerPos, playerPos, (AO - 0.8) / 0.2);", LIGHTING,
                "void main() {", FETCH, "vec3 normalM = mat3(gbufferModelView) * texture4.rgb;",
                "int materialMaskInt = int(texture6.g * 255.1);", OPAQUE, REF_NORMAL,
                "vec4 reflection = GetReflection(refNormal,", "// ERYDON conductor reflection response")) return source;
        return source.replace(SHADE, "bool oikosSilverRay = false;\n" + SHADE)
                .replace(OPAQUE, OPAQUE + "\n                oikosSilverRay = opaqueSurface && materialMaskInt == 245 && " + PANE + ";")
                // Wall mirrors are planar. Keep one cardinal normal across
                // every pane, including near a normal-map tile boundary.
                .replace(REF_NORMAL, REF_NORMAL + "\n            if (oikosSilverRay) refNormal = mat3(gbufferModelView) * round(texture4.rgb);")
                // A filtered edge sample otherwise includes another sprite
                // in the atlas. Inset by half a texel at the coarser mip.
                .replace(ATLAS, """
                    if (oikosSilverRay) {
                        float inset = min(0.5, 0.5 * exp2(ceil(max(lod, 0.0))) / texelsPerBlock);
                        textureCoord = faceData.textureBounds.xy + 2.0 * textureRadVec2
                                * clamp(localTexCoord, inset, 1.0 - inset);
                    }
                    """ + ATLAS)
                // CU's AO spans 0.4..1, but (AO - 0.8) / 0.2 can go as low
                // as -2. Keep that light lookup between face and cell centre.
                .replace(OCCLUSION, OCCLUSION + "\n    if (oikosSilverRay) AO = 0.8 + 0.2 * AO;")
                // The hit already carries block light to the fourth power.
                // Recover its square as warm fill where the volume is dark.
                .replace(LIGHTING, LIGHTING + """

                    if (oikosSilverRay) {
                        vec3 bounce = vec3(0.14) + vec3(0.26, 0.21, 0.16) * sqrt(faceData.lightmap.x);
                        lighting = max(lighting, bounce);
                    }
                    """);
    }

    // Run after CU's terrain lighting but before it packs deferred material masks. Both the
    // lighting and the projection in a local sample are already evaluated on the other wall.
    // Let CU handle uncovered pixels (open sky, out of range), and never reflect the frame.
    private static String projectRoom(String fragment) {
        if (fragment.contains("voxelBlockLighting") || fragment.contains("readSurfaceVoxelBlocklight")
                || !fragment.contains("oikosLightAt(")
                || !fragment.contains("in vec2 texCoord;") || !fragment.contains("vec3 playerPos =")
                || !fragment.contains("float smoothnessD =") || !fragment.contains("materialMask =")
                || fragment.contains("oikosMirrorPlane")) return fragment;
        int main = fragment.indexOf("void main()");
        String write = "gl_FragData[0] = color;";
        int out = fragment.indexOf(write);
        if (main < 0 || main != fragment.lastIndexOf("void main()") || out <= main || fragment.lastIndexOf(write) != out) return fragment;
        String bounds = "uniform vec4 " + UNIFORM + ";";
        if (fragment.contains(UNIFORM) && !fragment.contains(bounds)) return fragment;
        // ERYDON already tags the quad by its flat atlas midpoint. Standalone
        // Complementary has no Silver Gloss material ID, so use its sprite UV.
        boolean coated = fragment.contains("erydonMetalPacked = 0.375;");
        String plate = coated ? "mat == 12061 && all(greaterThan(midCoord, oikosSilverBounds.xy))"
                + " && all(lessThan(midCoord, oikosSilverBounds.zw))"
                : "all(greaterThan(texCoord, oikosSilverBounds.xy)) && all(lessThan(texCoord, oikosSilverBounds.zw))";
        return fragment.substring(0, main) + (fragment.contains(bounds) ? "" : bounds + "\n") + """
                uniform vec4 oikosMirrorPlane;
                uniform sampler2D oikosMirrorRoom;
                """ + fragment.substring(main, out) + """
                if (oikosMirrorPlane.w != 0.0 && %s) {
                    vec3 delta = playerPos - oikosMirrorPlane.xyz;
                    vec3 local = oikosMirrorPlane.w > 0.0 ? delta : delta.zyx;
                    vec2 uv = local.xy / abs(oikosMirrorPlane.w) + 0.5;
                    if (abs(local.z) < 0.016 && all(lessThan(abs(uv - 0.5), vec2(0.5)))) {
                        vec4 room = textureLod(oikosMirrorRoom, uv, 0.0);
                        if (room.a > 0.5) {
                            color.rgb = room.rgb / room.a;
                            smoothnessD = 0.0;
                            materialMask = 0.0;
                        }
                    }
                }
                """.formatted(plate) + fragment.substring(out);
    }

    private static String tagPane(String source) {
        if (source.contains(UNIFORM) || !source.contains(ALPHA) || !ordered(source, "flat in int mat;", MIDPOINT, OUTPUT)
                || !COATING.matcher(source).find()) return source;
        return source.replace(MIDPOINT, "uniform vec4 " + UNIFORM + ";\n" + MIDPOINT)
                .replace(OUTPUT, """
                    if (mat == 12061 && int(materialMask * 255.1) == 245
                            && all(greaterThan(midCoord, oikosSilverBounds.xy))
                            && all(lessThan(midCoord, oikosSilverBounds.zw))) erydonMetalPacked = 0.375;
                    """ + OUTPUT);
    }

    private static boolean silverBranch(String source, String mask, String statement) {
        String branch = "if (" + mask + " == 245) {";
        return !source.contains(PANE) && ordered(source, FETCH, branch, statement)
                && source.substring(source.indexOf(branch) + branch.length(), source.indexOf(statement)).isBlank();
    }

    private static boolean ordered(String source, String... anchors) {
        int cursor = 0;
        for (String anchor : anchors) {
            int at = source.indexOf(anchor);
            if (at < cursor || at != source.lastIndexOf(anchor)) return false;
            cursor = at + anchor.length();
        }
        return true;
    }
}

package com.oliver.oikos.client;

import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MirrorShaderTest {
    private static final String TERRAIN = """
            #version 330 compatibility
            flat out int mat;
            flat out vec2 midCoord;
            void main() {
                midCoord = (gl_TextureMatrix[0] * mc_midTexCoord).st;
                mat = int(mc_Entity.x + 0.5);
                erydonCtmPomApplyExactBounds(midCoord);
            }
            """;
    private static final String SILVER = "materialMask = OSIEBCA * (mat == 12061 ? 245.0 : 242.0);";
    private static final String SURFACE = """
            flat in int mat;
            flat in vec2 midCoord;
            float erydonMetalPacked = 1.0;
            """ + SILVER + """
            gl_FragData[1] = vec4(smoothnessD, materialMask, skyLightFactor, erydonMetalPacked);
            """;
    private static final String FETCH = "vec4 texture6 = texelFetch(colortex6, texelCoord, 0);";
    private static final String DEFERRED = FETCH + """
            if (materialMaskInt == 245) {
                fresnelM = min(0.99, max(pow3(fresnel) * 0.85 + 0.15, 0.9) * smoothnessD);
            }
            """;
    private static final String FILTER = """
            vec4 sampleBlurFilteredReflection(vec4 centerCol, vec3 centerNormal, vec3 nViewPos, float dither, float z0,
                                              out vec2 erydonMetalBlend) {
                vec4 texture6 = texelFetch(colortex6, texelCoord, 0);
                int erydonBlendMask = int(texture6.g * 255.1);
                if (erydonBlendMask == 245) {
                    erydonMetalBlend = vec2(-1.0, 0.0);
                }
                return sum / weightSum;
            }
            """;
    private static final String TRACE = """
            vec4 getShadedReflection(ivec3 voxelPos, vec3 oldPlayerPos, vec3 playerPos, vec3 rayDir, vec3 normal, uint mat, float dither) {
                vec2 textureRadVec2 = faceData.textureBounds.z * vec2(1.0, textureSizeAtlas.x / textureSizeAtlas.y);
                vec2 textureCoord = faceData.textureBounds.xy + 2.0 * textureRadVec2 * localTexCoord;
                float texelsPerBlock = 2.0 * textureRadVec2.x * textureSizeAtlas.x;
                float lod = log2(2.0 * virtualDist * texelsPerBlock / viewHeight);
                vec4 color = texture2DLod(textureAtlas, textureCoord, lod) * vec4(faceData.glColor, 1.0);
                faceData.lightmap = pow2(pow2(faceData.lightmap));
                float AO = getVoxelSpaceAO(voxelPos, ivec3(normal), localTexCoord);
                vec3 playerPosM = mix(centerPlayerPos, playerPos, (AO - 0.8) / 0.2);
                lighting = lighting * AO * directionalShading + emission * 0.8;
                return vec4(color.rgb * lighting + maRecolor, alphaFade);
            }
            void main() {
                vec4 texture6 = texelFetch(colortex6, texelCoord, 0);
                vec3 normalM = mat3(gbufferModelView) * texture4.rgb;
                int materialMaskInt = int(texture6.g * 255.1);
                bool opaqueSurface = z0 == z1;
                vec3 refNormal = normalM;
                vec4 reflection = GetReflection(refNormal, viewPos.xyz);
                // ERYDON conductor reflection response
            }
            """;

    @Test
    void selectSilverPerQuadBeforeThePomCorrection() {
        for (String pass : List.of("gbuffers_terrain", "gbuffers_terrain_cutout")) {
            String patched = MirrorShader.adaptVertex(pass, TERRAIN, SILVER);
            assertTrue(patched.startsWith("#version 330 compatibility\nuniform vec4 oikosSilverBounds;"));
            assertTrue(patched.contains("greaterThan(midCoord, oikosSilverBounds.xy)"));
            assertTrue(patched.contains("lessThan(midCoord, oikosSilverBounds.zw)"));
            assertTrue(patched.indexOf("mat = 12061;") > patched.indexOf("mat = int(mc_Entity.x"));
            assertTrue(patched.indexOf("mat = 12061;") < patched.indexOf("erydonCtmPomApplyExactBounds"));
            assertSame(patched, MirrorShader.adaptVertex(pass, patched, SILVER));
        }
    }

    @Test
    void leaveNativeMaterialAloneWithoutAnUnambiguousCompatiblePair() {
        String pass = "gbuffers_terrain";
        assertNull(MirrorShader.adaptVertex(pass, null, SILVER));
        assertSame(TERRAIN, MirrorShader.adaptVertex(pass, TERRAIN, null));
        assertSame(TERRAIN, MirrorShader.adaptVertex(pass, TERRAIN, SILVER.replace("245.0", "242.0")));
        assertSame(TERRAIN, MirrorShader.adaptVertex("gbuffers_water", TERRAIN, SILVER));
        for (String vertex : List.of(TERRAIN + TERRAIN, TERRAIN.replace("midCoord", "uv"),
                TERRAIN.replace("mc_Entity.x", "custom"), TERRAIN.replace("flat out int mat;", ""))) {
            assertSame(vertex, MirrorShader.adaptVertex(pass, vertex, SILVER));
        }
    }

    @Test
    void crystalGlazingRequiresErydonAndOnlyReassignsTheWinePaneSprite() {
        String pass = "gbuffers_water";
        String vertex = TERRAIN.replace("flat out vec2 midCoord;", "attribute vec4 mc_midTexCoord;");
        String fragment = "if (mat == 12057) {} float erydonGlazingReflection = 0.0;";
        var result = MirrorShader.adaptVertex(pass, vertex, fragment);
        assertTrue(result.contains("uniform vec4 oikosGlassBounds;"));
        assertTrue(result.contains("greaterThan(oikosGlassMid, oikosGlassBounds.xy)"));
        assertTrue(result.contains("lessThan(oikosGlassMid, oikosGlassBounds.zw))) mat = 12057;"));
        assertTrue(result.indexOf("mat = 12057;") > result.indexOf("mat = int(mc_Entity.x"));
        assertSame(result, MirrorShader.adaptVertex(pass, result, fragment));
        assertSame(vertex, MirrorShader.adaptVertex(pass, vertex, "mat == 12057"));
        assertSame(vertex, MirrorShader.adaptVertex("gbuffers_terrain", vertex, fragment));
        assertSame(TERRAIN, MirrorShader.adaptVertex(pass, TERRAIN, fragment));
        assertSame(fragment, MirrorShader.adaptFragment(pass, fragment));
    }

    @Test
    void onlyTagOikosSilverWithoutDisturbingTheCoatingOrConductors() {
        for (String pass : List.of("gbuffers_terrain", "gbuffers_terrain_cutout")) {
            String surface = MirrorShader.adaptFragment(pass, SURFACE);
            assertTrue(surface.contains("uniform vec4 oikosSilverBounds;"));
            assertTrue(surface.contains("mat == 12061 && int(materialMask * 255.1) == 245"));
            assertTrue(surface.contains("greaterThan(midCoord, oikosSilverBounds.xy)"));
            assertTrue(surface.contains("lessThan(midCoord, oikosSilverBounds.zw))) erydonMetalPacked = 0.375;"));
            assertTrue(surface.indexOf("erydonMetalPacked = 0.375;") < surface.indexOf("gl_FragData[1]"));
            assertSame(surface, MirrorShader.adaptFragment(pass, surface));
            assertEquals(MirrorShader.adaptVertex(pass, TERRAIN, SURFACE), MirrorShader.adaptVertex(pass, TERRAIN, surface));
        }
    }

    @Test
    void strengthenAndSharpenOnlyTheTaggedCoatingWithinExistingBufferPrecision() {
        String test = "if (abs(texture6.a - 0.375) < 0.00001) ";
        String deferred = MirrorShader.adaptFragment("deferred1", DEFERRED);
        assertEquals(DEFERRED, deferred.replace(test + "fresnelM = 0.99; else ", ""));
        assertTrue(deferred.contains(test));
        assertSame(deferred, MirrorShader.adaptFragment("deferred1", deferred));
        String filter = MirrorShader.adaptFragment("composite1", FILTER);
        assertTrue(filter.contains("erydonMetalBlend = vec2(-1.0, 0.0);"));
        assertTrue(filter.contains(test + "{"));
        assertTrue(filter.contains("return vec4(pane + shade * shade * (1.5 * pane + vec3(0.055)), centerCol.a);"));
        assertTrue(filter.contains("float shade = max(0.0, 1.0 - peak / 0.75);"));
        assertTrue(filter.contains("return sum / weightSum;"));
        assertSame(filter, MirrorShader.adaptFragment("composite1", filter));
        // ERYDON's RGBA16 tag and CU's signed 8-bit sqrt(reflectance).
        assertEquals(0.375, Math.round(0.375 * 65535) / 65535.0, 0.00001);
        assertEquals(126, Math.round(Math.sqrt(0.99) * 127));
    }

    @Test
    void keepSilverHitsInsideTheSpriteAndTheirLightSamplesInsideTheBlock() {
        String changed = MirrorShader.adaptFragment("composite", TRACE);
        assertTrue(changed.contains("oikosSilverRay = opaqueSurface && materialMaskInt == 245 && abs(texture6.a - 0.375) < 0.00001;"));
        assertTrue(changed.contains("if (oikosSilverRay) refNormal = mat3(gbufferModelView) * round(texture4.rgb);"));
        assertTrue(changed.contains("clamp(localTexCoord, inset, 1.0 - inset)"));
        assertTrue(changed.contains("if (oikosSilverRay) AO = 0.8 + 0.2 * AO;"));
        assertTrue(changed.contains("lighting = max(lighting, bounce);"));
        assertTrue(changed.indexOf("clamp(localTexCoord") < changed.indexOf("texture2DLod("));
        assertTrue(changed.indexOf("AO = 0.8") < changed.indexOf("mix(centerPlayerPos"));
        for (String call : List.of("GetReflection(", "texelFetch(", "texture2DLod(", "getVoxelSpaceAO(")) {
            assertEquals(changed.indexOf(call), changed.lastIndexOf(call));
        }
        assertSame(changed, MirrorShader.adaptFragment("composite", changed));
        for (String missing : List.of("textureRadVec2", "float lod", "lighting = lighting", "opaqueSurface",
                "int materialMaskInt", "vec4 texture6", "ERYDON conductor", "AO - 0.8")) {
            String source = TRACE.replace(missing, "unknown");
            assertSame(source, MirrorShader.adaptFragment("composite", source));
        }
        String ambiguous = TRACE + FETCH;
        assertSame(ambiguous, MirrorShader.adaptFragment("composite", ambiguous));
        assertSame(TRACE, MirrorShader.adaptFragment("gbuffers_water", TRACE));
    }

    @Test
    void shadowLiftIsMonotoneAndDoesNotClipHighlightsOrExtrapolateAmbientLight() {
        double previous = -1;
        for (int i=0; i<=2048; i++) {
            double peak = i / 1024.;
            double shade = Math.max(0, 1 - peak / .75);
            double value = peak + shade * shade * (1.5 * peak + .055);
            assertTrue(value > previous);
            if (peak <= .10) assertTrue(value > 2 * peak);
            if (peak >= .75) assertEquals(peak, value);
            previous = value;
            double occlusion = .4 + .6 * i / 2048.;
            double lookup = (.8 + .2 * occlusion - .8) / .2;
            assertTrue(lookup >= 0 && lookup <= 1);
        }
    }

    @Test
    void skipVariantsWithoutMatchingMaterialStorageOrSilverBranches() {
        assertNull(MirrorShader.adaptFragment("deferred1", null));
        for (String source : List.of(SURFACE, DEFERRED, FILTER)) {
            assertSame(source, MirrorShader.adaptFragment("composite", source));
            assertSame(source, MirrorShader.adaptFragment("gbuffers_water", source));
        }
        for (String source : List.of(SURFACE + SURFACE, SURFACE.replace("midCoord", "uv"),
                SURFACE.replace("245.0", "242.0"), SURFACE.replace("1.0;", "0.0;"))) {
            assertSame(source, MirrorShader.adaptFragment("gbuffers_terrain", source));
        }
        for (String source : List.of(DEFERRED + FETCH, DEFERRED.replace("vec4", "vec3"),
                DEFERRED.replace("== 245", "== 242"), DEFERRED.replace("{", "{}"))) {
            assertSame(source, MirrorShader.adaptFragment("deferred1", source));
        }
        for (String source : List.of(FILTER + FILTER, FILTER.replace(FETCH, ""), FILTER.replace("centerCol", "other"),
                FILTER.replace("== 245", "== 244"))) {
            assertSame(source, MirrorShader.adaptFragment("composite1", source));
        }
    }

    @Test
    void reloadUsesFreshAtlasCoordinatesAndNeverCoatsTheMissingSprite() {
        var atlas = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/atlas/blocks.png");
        try (var plate = sprite("oikos:block/bedroom/silver"); var missing = sprite("minecraft:missingno")) {
            MirrorShader.silver(new TextureAtlasSprite(atlas, plate, 64, 32, 16, 0) {});
            assertEquals(new Vector4f(.25f, 0f, .5f, .5f), MirrorShader.bounds());
            MirrorShader.silver(new TextureAtlasSprite(atlas, plate, 32, 64, 0, 48) {});
            assertEquals(new Vector4f(0f, .75f, .5f, 1f), MirrorShader.bounds());
            MirrorShader.silver(new TextureAtlasSprite(atlas, missing, 32, 64, 0, 0) {});
            assertEquals(new Vector4f(), MirrorShader.bounds());
            try (var pane = sprite("oikos:block/wine/glass")) {
                MirrorShader.glass(new TextureAtlasSprite(atlas, pane, 32, 64, 16, 48) {});
                assertEquals(new Vector4f(.5f, .75f, 1, 1), MirrorShader.glassBounds());
                assertEquals(new Vector4f(), MirrorShader.bounds());
                MirrorShader.glass(new TextureAtlasSprite(atlas, missing, 32, 64, 0, 0) {});
                assertEquals(new Vector4f(), MirrorShader.glassBounds());
            }
        }
    }

    private static SpriteContents sprite(String name) {
        return new SpriteContents(ResourceLocation.parse(name), new FrameSize(16, 16), new NativeImage(16, 16, false),
                net.minecraft.server.packs.resources.ResourceMetadata.EMPTY);
    }

    private static final String LIGHTED = """
            #version 330 compatibility
            in vec2 texCoord;
            float oikosLightAt(vec3 point, vec3 normal, vec3 shading) { return 0.0; }
            void main() {
                vec3 playerPos = vertexPos;
                float smoothnessD = 1.0, materialMask = 245.0 / 255.0;
                DoLighting(color);
                gl_FragData[0] = color;
                gl_FragData[1] = vec4(smoothnessD, materialMask, 0.0, 0.0);
            }
            """;

    @Test
    void localSamplesReplaceOnlyCoveredPlatePixelsAfterLighting() {
        for (String pass : List.of("gbuffers_terrain", "gbuffers_terrain_cutout")) {
            String patched = MirrorShader.adaptFragment(pass, LIGHTED);
            assertTrue(patched.contains("uniform sampler2D oikosMirrorRoom;"));
            assertTrue(patched.contains("greaterThan(texCoord, oikosSilverBounds.xy)"));
            assertTrue(patched.contains("lessThan(texCoord, oikosSilverBounds.zw)"));
            assertTrue(patched.contains("abs(local.z) < 0.016"));
            int valid = patched.indexOf("room.a > 0.5");
            assertTrue(valid > patched.indexOf("DoLighting(color)"));
            assertTrue(valid < patched.indexOf("materialMask = 0.0"));
            assertTrue(valid < patched.indexOf("smoothnessD = 0.0"));
            assertTrue(patched.indexOf("materialMask = 0.0") < patched.indexOf("gl_FragData[0]"));
            assertSame(patched, MirrorShader.adaptFragment(pass, patched));
        }
    }

    @Test
    void projectionSharesOneSilverUniformAndPreservesTheGlossFallback() {
        var source = LIGHTED.replace("in vec2 texCoord;", "in vec2 texCoord;\nflat in int mat;\nflat in vec2 midCoord;")
                .replace("DoLighting(color);", "float erydonMetalPacked = 1.0;\n" + SILVER + "\nDoLighting(color);")
                .replace("0.0, 0.0);", "skyLightFactor, erydonMetalPacked);");
        String patched = MirrorShader.adaptFragment("gbuffers_terrain", source);
        assertEquals(1, patched.lines().filter(line -> line.contains("uniform vec4 oikosSilverBounds;")).count());
        assertTrue(patched.contains("oikosMirrorPlane.w != 0.0 && mat == 12061 && all(greaterThan(midCoord,"));
        assertTrue(patched.indexOf("room.a > 0.5") < patched.indexOf("erydonMetalPacked = 0.375;"));
        assertTrue(patched.contains("int(materialMask * 255.1) == 245"));
        assertSame(patched, MirrorShader.adaptFragment("gbuffers_terrain", patched));
        var voxels = LIGHTED + "voxelBlockLighting";
        assertSame(voxels, MirrorShader.adaptFragment("gbuffers_terrain", voxels));
    }

    @Test
    void unknownSourcesAndPassesKeepTheirOwnMaterial() {
        assertNull(MirrorShader.adaptFragment("gbuffers_terrain", null));
        for (String pass : List.of("gbuffers_entities", "gbuffers_water", "shadow", "deferred")) {
            assertSame(LIGHTED, MirrorShader.adaptFragment(pass, LIGHTED));
        }
        for (String marker : List.of("oikosLightAt(", "in vec2 texCoord;", "vec3 playerPos =",
                "float smoothnessD =", "materialMask =", "void main()", "gl_FragData[0] = color;")) {
            String foreign = LIGHTED.replace(marker, "");
            assertSame(foreign, MirrorShader.adaptFragment("gbuffers_terrain", foreign));
        }
        String ambiguous = LIGHTED + LIGHTED;
        assertSame(ambiguous, MirrorShader.adaptFragment("gbuffers_terrain", ambiguous));
    }

    @Test
    void centreUsesTheExactMeshPlaneEvenOnRecessedPanels() {
        var origin = new BlockPos(-133, 64, 237);
        for (Direction front : Direction.Plane.HORIZONTAL) for (int inset = 0; inset < 8; inset++) {
            var fromBack = Vec3.atCenterOf(origin).relative(front, -.5);
            var expected = fromBack.relative(front, 2 / 64.0 - inset / 8.0);
            assertEquals(expected, MirrorScene.centre(origin, front, inset));
        }
    }

    @Test
    void daylightDropsInsideAtNightAndUnderCloudCover() {
        assertEquals(1f, MirrorSurface.daylight(0, 0));
        assertTrue(MirrorSurface.daylight(.5f, 0) < .1f);
        assertTrue(MirrorSurface.daylight(0, 1) < MirrorSurface.daylight(0, 0));
    }

    @Test
    void areaBudgetPreservesLargeFacesAndDegenerateTriangleQuads() {
        int one = Float.floatToIntBits(1);
        int[] face = {0,0,0, one,0,0, one,one,0, 0,one,0};
        assertEquals(2f, MirrorMesh.twiceArea(face, 3));
        face[9] = one;
        assertEquals(1f, MirrorMesh.twiceArea(face, 3));
    }
}

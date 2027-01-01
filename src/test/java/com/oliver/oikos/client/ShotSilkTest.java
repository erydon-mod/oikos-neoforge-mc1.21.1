package com.oliver.oikos.client;

import com.oliver.oikos.SilkColour;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class ShotSilkTest {
    private static final String VERTEX = """
            flat out vec2 midCoord;
            void main() {
                midCoord = (gl_TextureMatrix[0] * mc_midTexCoord).st;
                erydonCtmPomApplyExactBounds(midCoord);
            }
            """;
    private static final String FRAGMENT = """
            flat in vec2 midCoord;
            uniform mat4 gbufferModelViewInverse;
            uniform vec3 cameraPosition;
            vec3 lightVec = sunVec;
            void DoLighting(inout vec4 color, inout vec3 shadowMult, vec3 playerPos,
                            vec3 worldGeoNormal, vec3 normalM) {
                vec3 blockLighting = lightmapXM * blocklightCol;
                blockLighting *= 1.00;
                vec3 lightHighlight = vec3(0.0);
                vec3 finalDiffuse = ao * (blockLighting + ambient);
                color.rgb *= finalDiffuse;
                color.rgb += lightHighlight;
            }
            """;

    @Test
    void onlySilkReplacesTheHighlightAndKeepsThePacksLighting() {
        for (String pass : List.of("gbuffers_terrain", "gbuffers_terrain_cutout")) {
            String lit = PictureLightShader.adapt(pass, FRAGMENT, null);
            var pair = ShotSilk.adapt(pass, VERTEX, lit);
            assertNotNull(pair);
            String v = pair.vertex(), f = pair.fragment();
            assertTrue(v.contains("flat out vec4 oikosSilk;"));
            assertTrue(v.contains("oikosSilk = vec4(0.0);"));
            assertTrue(v.contains("erydonCtmPomApplyExactBounds(midCoord);"));
            for (int i = 0; i < 14; i++) assertTrue(v.contains("oikosSilkInside(midCoord, oikosSilkBounds" + i + ")"));
            assertTrue(f.contains("flat in vec4 oikosSilk;"));
            assertTrue(f.contains("oikosLightAt(playerPos, worldGeoNormal"));
            int silk = f.indexOf("if (oikosSilk.w > 0.0)");
            assertTrue(silk > f.indexOf("vec3 finalDiffuse"));
            assertTrue(f.indexOf("lightHighlight = oikosSilkLight") > silk);
            assertTrue(f.indexOf("color.rgb *= finalDiffuse;") > silk);
            assertTrue(f.contains("oikosSilkWorld * lightVec, shadowMult, finalDiffuse"));
            assertNull(ShotSilk.adapt(pass, v, f));
        }
    }

    @Test
    void skipBothStagesIfThePairIsUnfamiliar() {
        String pass = "gbuffers_terrain";
        assertNull(ShotSilk.adapt("shadow", VERTEX, FRAGMENT));
        assertNull(ShotSilk.adapt(pass, null, FRAGMENT));
        assertNull(ShotSilk.adapt(pass, VERTEX, null));
        assertNull(ShotSilk.adapt(pass, VERTEX + VERTEX, FRAGMENT));
        assertNull(ShotSilk.adapt(pass, VERTEX.replace("midCoord", "uv"), FRAGMENT));
        for (String key : List.of("cameraPosition", "lightVec", "normalM", "shadowMult", "midCoord",
                "finalDiffuse", "lightHighlight", "vec3 lightHighlight", "vec3 finalDiffuse", "DoLighting", "gbufferModelViewInverse")) {
            assertNull(ShotSilk.adapt(pass, VERTEX, FRAGMENT.replace(key, "other")));
        }
        assertNull(ShotSilk.adapt(pass, VERTEX, FRAGMENT + "color.rgb *= finalDiffuse;"));
    }

    static class Uniforms {
        final Map<String, Supplier<Vector4f>> data = new HashMap<>();

        public void uniform(Object frame, String name, Supplier<Vector4f> value) {
            data.put(name, value);
        }
    }

    @Test
    void suppliersFollowAtlasReloadAndRejectUnrelatedSprites() throws ReflectiveOperationException {
        var uniforms = new Uniforms();
        ShotSilk.uniforms(Uniforms.class.getMethod("uniform", Object.class, String.class, Supplier.class), uniforms, null);
        assertEquals(15, uniforms.data.size());
        var yarn = uniforms.data.get("oikosSilkBounds0");
        var atlas = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/atlas/blocks.png");
        var colour = SilkColour.DUCK_EGG;
        try (var fabric = new SpriteContents(ResourceLocation.parse("oikos:block/silk/duck_egg"), new FrameSize(16, 16),
                new NativeImage(16, 16, false), net.minecraft.server.packs.resources.ResourceMetadata.EMPTY)) {
            var first = new TextureAtlasSprite(atlas, fabric, 32, 64, 0, 16) {};
            ShotSilk.register(colour, false, first);
            assertEquals(new Vector4f(0, .25f, .5f, .5f), yarn.get());
            assertSame(yarn.get(), yarn.get());
            ShotSilk.register(colour, false, new TextureAtlasSprite(atlas, fabric, 32, 64, 16, 48) {});
            assertEquals(new Vector4f(.5f, .75f, 1, 1), yarn.get());
            ShotSilk.register(colour, true, first);
            assertEquals(new Vector4f(), uniforms.data.get("oikosSilkBounds1").get());
        } finally {
            ShotSilk.register(colour, false, null);
            ShotSilk.register(colour, true, null);
        }
        assertEquals(new Vector4f(), yarn.get());
    }
}

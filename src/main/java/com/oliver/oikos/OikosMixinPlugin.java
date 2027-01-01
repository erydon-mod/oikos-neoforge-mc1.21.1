package com.oliver.oikos;

import com.google.gson.JsonParser;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Load only the compatibility hooks for the installed mods and distribution. */
public final class OikosMixinPlugin implements IMixinConfigPlugin {
    private boolean common;

    @Override
    public void onLoad(String mixinPackage) {
        common = mixinPackage.equals("com.oliver.oikos.mixin.cabinet");
    }

    // Both the target and descriptor are private to the installed Lithium build.
    static boolean supportsSweeper(String version) {
        return "0.15.4+mc1.21.1".equals(version);
    }

    @Override
    public List<String> getMixins() {
        var hooks = new ArrayList<String>();
        if (common) {
            if (supportsSweeper(version("lithium")) && hasClass("lithium",
                    "net/caffeinemc/mods/lithium/common/entity/movement/ChunkAwareBlockCollisionSweeper")) {
                hooks.add("SpiralStairCollisionSweeperMixin");
            }
            if (hasClass("erydon", "com/oliver/erydon/command/ErydonSwapFamilyDatabase$AvailabilityIndex")) {
                hooks.add("ErydonSwapMixin");
            }
            String packet = "com/moulberry/axiom/packets/AxiomServerboundSetBuffer";
            if (hasClass("axiom", packet + "$SetBlockBufferChunkProcessHandler")) {
                hooks.add("AxiomStackMixin");
            } else if (hasClass("axiom", packet)) {
                hooks.add("AxiomLegacyStackMixin");
            }
            return hooks;
        }

        // NeoForge registers both mixin configurations. Dynamic additions need their own side check.
        if (FMLEnvironment.dist != Dist.CLIENT) {
            if (FMLEnvironment.production || System.getProperty("fml.junit.argsfile") == null) return hooks;
            // NeoForge JUnit loads as a server, then exposes client classes to the test worker.
            // Run JUnitMain's distribution switch before resolving the client mixin targets.
            var cleaner = (net.neoforged.fml.common.asm.RuntimeDistCleaner)
                    cpw.mods.modlauncher.Launcher.INSTANCE.environment().findLaunchPlugin("runtimedistcleaner").orElseThrow();
            cleaner.setDistribution(null);
            try (var input = getClass().getResourceAsStream("/oikos.doors.mixins.json");
                 var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("client")
                        .forEach(entry -> hooks.add(entry.getAsString()));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        String book = version("lithotheca");
        if (book != null && Set.of("1.0.1", "1.0.2", "1.0.3").contains(book)) {
            hooks.add("LithothecaProfileMixin");
        }
        if (hasClass("erydon", "com/oliver/erydon/client/pom/MetallicLookupTexture")) {
            hooks.add("ErydonBronzeMixin");
        }
        if (hasClass("axiom", "com/moulberry/axiom/render/BlockRenderCache")) {
            hooks.add("AxiomInventoryIconMixin");
        }
        if (supportsPictureLights()) {
            hooks.addAll(List.of("PictureLightWorldMixin", "PictureLightProgramMixin",
                    "PictureLightUniformMixin", "PictureLightSamplerMixin", "MirrorProgramMixin"));
        }
        hooks.addAll(terrainHooks(version("sodium"), version("indium"), version("iris"),
                hasClass("daedalon", "com/oliver/daedalon/mixin/client/iris/XHFPTerrainVertexMixin")));
        return hooks;
    }

    // Mixin selection precedes the mod construction and client events.
    private static String version(String id) {
        var file = LoadingModList.get().getModFileById(id);
        if (file == null) return null;
        return file.getMods().stream().filter(mod -> id.equals(mod.getModId()))
                .map(mod -> mod.getVersion().toString()).findFirst().orElse(null);
    }

    private static boolean hasClass(String id, String path) {
        var file = LoadingModList.get().getModFileById(id);
        return file != null && Files.isRegularFile(file.getFile().findResource(path + ".class"));
    }

    static List<String> terrainHooks(String sodium, String indium, String iris, boolean daedalonWater) {
        if (!"0.6.13+mc1.21.1".equals(sodium) || indium != null || !supportsIris(iris)) return List.of();
        // These Sodium builds emit Fabric quads directly. Daedalon supplies
        // the shared water bridge only when its terrain hook is present.
        var hooks = new ArrayList<>(List.of("IrisSofaNormalsMixin"));
        if (!daedalonWater) hooks.addAll(List.of("IrisWaterIdsMixin", "IrisWaterVertexMixin", "IrisWaterProgramMixin"));
        return hooks;
    }

    static boolean supportsIris(String version) {
        return "1.8.8+mc1.21.1".equals(version);
    }

    /** Gate both the Iris hooks and the client chunk index on the same API version. */
    public static boolean supportsPictureLights() {
        return supportsIris(version("iris"));
    }

    @Override public boolean shouldApplyMixin(String target, String mixin) { return true; }
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> ours, Set<String> others) {}
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}

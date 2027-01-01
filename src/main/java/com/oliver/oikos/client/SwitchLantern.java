package com.oliver.oikos.client;

import net.minecraft.world.level.block.state.BlockState;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.util.StringRepresentable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Daedalon emits its OBJ lanterns through the Fabric terrain renderer only.
 * Their vanilla quad list is empty and one full hanging body has over 30,000
 * triangles. Use the placed outline, finish and six-sided silhouette on the map.
 */
final class SwitchLantern {
    private SwitchLantern() {}

    static boolean supports(BlockState state) {
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return id.getNamespace().equals("daedalon") &&
                (id.getPath().equals("lantern_chain") || id.getPath().endsWith("_lantern"));
    }

    private static String value(BlockState state, String name) {
        var key = state.getBlock().getStateDefinition().getProperty(name);
        return key != null && state.getValue(key) instanceof StringRepresentable s ? s.getSerializedName() : "";
    }

    static Form form(BlockState state, VoxelShape shape) {
        var outline = shape.isEmpty() ? new AABB(0,0,0,1,1,1) : shape.bounds();
        boolean chain = !state.hasProperty(BlockStateProperties.LIT);
        return form(value(state, "mount"), value(state, "size").equals("large"), outline,
                chain, !chain && state.getValue(BlockStateProperties.LIT));
    }

    // The outline covers the owner cell. A large body can also occupy a helper
    // cell above or below it. Match both the body and its pin to the burner.
    static Form form(String mount, boolean large, AABB outline, boolean chain, boolean lit) {
        boolean hanging = mount.equals("hanging");
        double height = chain ? 1 : large ? 1.25 : .75;
        double bottom = chain || mount.equals("pier") ? 0 : hanging ? .5 - height : .5 - height/2;
        var centre = outline.getCenter();
        double radius = chain ? .026 : .5 * Math.max(outline.getXsize(), outline.getZsize());
        return new Form(centre.x, bottom, centre.z, height, radius, hanging, chain, lit);
    }

    private static final double[] DX = {0, .866, .866, 0, -.866, -.866};
    private static final double[] DZ = {1, .5, -.5, -1, -.5, .5};
    private static final double[] Y = {0, .1, .22, .27, .28, .61, .64, .69, .85, 1};
    private static final double[] WIDTH = {.09, .21, 1, 1, .73, .73, .96, .96, .68, .12};

    record Form(double x, double bottom, double z, double height, double radius,
                boolean hanging, boolean chain, boolean lit) {
        int quads() {
            return chain ? 6 : 6*(Y.length-1+(hanging ? 1 : 0));
        }

        Vec3 centre(BlockPos pos) {
            return Vec3.atLowerCornerOf(pos).add(x, bottom + height * (chain ? .5 : .445), z);
        }

        void draw(BufferBuilder buf, BlockPos relative, TextureAtlasSprite stone, TextureAtlasSprite bulb) {
            var base = Vec3.atLowerCornerOf(relative).add(x, bottom, z);
            if (chain) {
                ring(buf, base, stone, 0, radius, 1, radius, .5);
                return;
            }
            for (int i = 1; i < Y.length; i++) {
                boolean pane = i == 5;
                double shade = pane ? lit ? 1.35 : .36 : lit ? .93 : .69;
                ring(buf, base, pane ? bulb : stone, Y[i-1]*height, WIDTH[i-1]*radius,
                        Y[i]*height, WIDTH[i]*radius, shade);
            }
            if (hanging) ring(buf, base, stone, height, .026, height+.5, .026, .5);
        }
    }

    private static void ring(BufferBuilder buf, Vec3 base, TextureAtlasSprite sprite,
                             double y, double r, double top, double width, double shade) {
        for (int i = 0; i < 6; i++) {
            int j = (i+1)%6;
            int light = (int)Math.min(255, 255*shade*(.78+.18*DX[i]));
            vertex(buf, base, sprite, i, y, r, light, 2, 14);
            vertex(buf, base, sprite, j, y, r, light, 14, 14);
            vertex(buf, base, sprite, j, top, width, light, 14, 2);
            vertex(buf, base, sprite, i, top, width, light, 2, 2);
        }
    }

    private static void vertex(BufferBuilder buf, Vec3 base, TextureAtlasSprite sprite, int i, double y, double r,
                               int light, int u, int v) {
        buf.addVertex((float)(base.x + DX[i]*r), (float)(base.y+y), (float)(base.z + DZ[i]*r))
                .setUv(sprite.getU(u / 16f), sprite.getV(v / 16f)).setColor(light, light, light, 255);
    }
}

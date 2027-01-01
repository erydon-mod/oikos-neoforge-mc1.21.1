package com.oliver.oikos.client;

import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.util.TriState;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.MeshBuilder;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/** Shared OIK1 loader. Orient first, then project every board onto the Synapheia grid. */
class FurnitureMeshes {
    static final int WOOD = 0, INLAY = 1, PALETTE = 2, GLASS = 3, BRASS = 4, WATER = 5, JET = 6;
    final Renderer renderer;
    final TextureAtlasSprite palette, brass, water;
    private final Map<String, Mesh[]> groups = new HashMap<>();

    FurnitureMeshes(Renderer renderer, String asset, TextureAtlasSprite palette) {
        this(renderer, asset, palette, null);
    }

    // Optional finishes follow the five built-in materials in the OIK1 table.
    record Finish(TextureAtlasSprite sprite, RenderMaterial material) {}

    FurnitureMeshes(Renderer renderer, String asset, TextureAtlasSprite palette, TextureAtlasSprite brass, Finish... finishes) {
        this(renderer, asset, palette, brass, null, finishes);
    }

    FurnitureMeshes(Renderer renderer, String asset, TextureAtlasSprite palette, TextureAtlasSprite brass, TextureAtlasSprite water) {
        this(renderer, asset, palette, brass, water, new Finish[0]);
    }

    private FurnitureMeshes(Renderer renderer, String asset, TextureAtlasSprite palette, TextureAtlasSprite brass,
                            TextureAtlasSprite water, Finish[] finishes) {
        this.water = water;
        this.renderer = renderer;
        this.palette = palette;
        this.brass = brass;
        RenderMaterial solid = renderer.materialFinder().blendMode(BlendMode.SOLID).find();
        RenderMaterial translucent = renderer.materialFinder().blendMode(BlendMode.TRANSLUCENT).find();
        RenderMaterial liquid = water == null ? null : renderer.materialFinder().blendMode(BlendMode.TRANSLUCENT)
                .disableDiffuse(true).ambientOcclusion(TriState.FALSE).find();
        MeshBuilder[] builders = new MeshBuilder[4];
        for (int i = 0; i < 4; i++) builders[i] = renderer.meshBuilder();

        // OIK1 uses fixed point coordinates, 1/256 of a native texel for
        // positions and 1/1024 of a model UV unit for textures.
        try (var file = FurnitureMeshes.class.getResourceAsStream(asset)) {
            if (file == null) throw new IOException("Missing " + asset);
            try (var input = new DataInputStream(new BufferedInputStream(new GZIPInputStream(file)))) {
                int magic = input.readInt();
                // OIK2 keeps the authors' floating point positions for wood-only
                // components. World-aligned grain replaces all stored UVs.
                boolean floatBoards = magic == 0x4f494b32;
                // OIK3 carries the fitted fabric normal at each vertex. Silk UVs
                // stay local until the state selects its dye at emission time.
                boolean tailored = magic == 0x4f494b33;
                if (!floatBoards && !tailored && magic != 0x4f494b31) throw new IOException("Unknown furniture mesh version");
                int count = input.readUnsignedShort();
                for (int group = 0; group < count; group++) {
                    String name = input.readUTF();
                    int faces = input.readUnsignedShort();
                    // The window bank contains UV-mapped glass and lead as well
                    // as timber sills that cross the boundaries of their cell.
                    boolean window = name.startsWith("window/");
                    // Round downlights and inventory icons never need the other three orientations.
                    boolean fixed = (floatBoards || tailored || window || finishes.length != 0) && name.endsWith("/icon")
                            || name.contains("_spotlight") || name.equals("spotlight/back");
                    var emitters = new QuadEmitter[4];
                    for (int i = 0; i < 4; i++) emitters[i] = builders[i].getEmitter();
                    for (int j = 0; j < faces; j++) {
                        int kind = input.readUnsignedByte();
                        TextureAtlasSprite material = kind == BRASS ? brass : palette;
                        RenderMaterial surface = kind == GLASS ? translucent : solid;
                        // The bathroom bank uses the first two optional finish slots for water.
                        boolean isWater = water != null && (kind == WATER || kind == JET);
                        boolean silk = tailored && (kind == 5 || kind == 6);
                        if (isWater) {
                            material = water;
                            surface = liquid;
                        } else if (kind > BRASS && !silk) {
                            int index = kind - BRASS - 1;
                            if (index >= finishes.length) throw new IOException("Unknown finish in " + name);
                            material = finishes[index].sprite();
                            surface = finishes[index].material();
                        }
                        if (!silk && material == null && kind >= PALETTE) {
                            throw new IOException("Unknown material in " + name);
                        }
                        for (int i = 3; i >= 0; i--) {
                            // Left to right on the north face is decreasing X.
                            float x = 1 - (floatBoards ? input.readFloat() : input.readShort() / 16384f);
                            float y = floatBoards ? input.readFloat() : input.readShort() / 16384f;
                            float z = floatBoards ? input.readFloat() : input.readShort() / 16384f;
                            float u = floatBoards ? 0 : input.readUnsignedShort() / 1024f;
                            float v = floatBoards ? 0 : input.readUnsignedShort() / 1024f;
                            if (tailored) {
                                float nx = -input.readByte() / 127f;
                                float ny = input.readByte() / 127f;
                                float nz = input.readByte() / 127f;
                                if (silk) {
                                    emitters[Direction.NORTH.get2DDataValue()].normal(i, nx, ny, nz);
                                    if (!fixed) {
                                        emitters[Direction.EAST.get2DDataValue()].normal(i, -nz, ny, nx);
                                        emitters[Direction.SOUTH.get2DDataValue()].normal(i, -nx, ny, -nz);
                                        emitters[Direction.WEST.get2DDataValue()].normal(i, nz, ny, -nx);
                                    }
                                }
                            }
                            if (kind >= PALETTE && !isWater && !silk) {
                                u = material.getU(u / 16f);
                                v = material.getV(v / 16f);
                            }
                            emitters[Direction.NORTH.get2DDataValue()].pos(i, x, y, z).uv(i, u, v);
                            if (fixed) continue;
                            emitters[Direction.EAST.get2DDataValue()].pos(i, 1-z, y, x).uv(i, u, v);
                            emitters[Direction.SOUTH.get2DDataValue()].pos(i, 1-x, y, 1-z).uv(i, u, v);
                            emitters[Direction.WEST.get2DDataValue()].pos(i, z, y, 1-x).uv(i, u, v);
                        }
                        for (QuadEmitter out : emitters) {
                            if (fixed && out != emitters[Direction.NORTH.get2DDataValue()]) continue;
                            int tag = kind;
                            if (floatBoards || window && kind == WOOD || tailored && kind < PALETTE)
                                tag |= projectBoard(out);
                            else if (!silk) finishFace(out, kind < PALETTE);
                            if (isWater) projectWater(out, water, name.contains("_large_sink/"));
                            if (surface.emissive()) out.lightmap(0xf000f0, 0xf000f0, 0xf000f0, 0xf000f0);
                            out.color(-1, -1, -1, -1).colorIndex(-1).tag(tag).material(surface).emit();
                        }
                    }
                    Mesh[] baked = new Mesh[4];
                    for (int i = 0; i < 4; i++) baked[i] = builders[i].build();
                    if (groups.put(name, baked) != null) throw new IOException("Duplicate furniture part " + name);
                }
                if (input.read() != -1) throw new IOException("Trailing data in " + asset);
            }
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    // Contained water uses a one-block repeat. Cuts at cell boundaries
    // coincide with the texture wrap, including across the width of a run.
    private static void projectWater(QuadEmitter out, TextureAtlasSprite sprite, boolean wideBasin) {
        var axis = out.lightFace().getAxis();
        // The pedestal sink's stream sits one tile above its owning block.
        // Pick a single tile per side so a vertex on a seam stays on that side.
        int row = axis == Direction.Axis.Y ? 0 : cell(out.y(0), out.y(1), out.y(2), out.y(3));
        for (int i = 0; i < 4; i++) {
            float u = axis == Direction.Axis.X ? out.z(i) : out.x(i);
            float v = axis == Direction.Axis.Y ? out.z(i) : 1 + row - out.y(i);
            // A wide basin uses one continuous water tile across its 1.5 m rim.
            if (wideBasin && axis == Direction.Axis.Y) {
                u = .5f + (u - .5f) * (2f / 3);
                v = .5f + (v - .5f) * (2f / 3);
            }
            out.uv(i, u, v);
        }
        out.spriteBake(sprite, MutableQuadView.BAKE_NORMALIZED);
    }

    // Projecting crests and mouldings have already been cut at tile seams.
    // Keep each piece in its own atlas tile without moving the geometry.
    static int projectBoard(QuadEmitter out) {
        Direction face = out.lightFace();
        int dx = face.getAxis() == Direction.Axis.X ? 0 : cell(out.x(0),out.x(1),out.x(2),out.x(3));
        int dy = face.getAxis() == Direction.Axis.Y ? 0 : cell(out.y(0),out.y(1),out.y(2),out.y(3));
        int dz = face.getAxis() == Direction.Axis.Z ? 0 : cell(out.z(0),out.z(1),out.z(2),out.z(3));
        var n = out.faceNormal();
        for (int i = 0; i < 4; i++) {
            out.uv(i, Synapheia.u(face, out.x(i)-dx, out.z(i)-dz) * 16,
                    Synapheia.v(face, out.y(i)-dy, out.z(i)-dz) * 16);
            out.normal(i, n.x(), n.y(), n.z());
        }
        return ((dx & 255) << 8) | ((dy & 255) << 16) | (dz << 24);
    }

    private static int cell(float a, float b, float c, float d) {
        return (int)Math.floor((a + b + c + d) * .25);
    }

    // Orient and size a board first. Its light face determines which world
    // plane carries its texture, including the reveals on a recessed panel.
    static void finishFace(QuadEmitter out, boolean wood) {
        if (wood) {
            Direction face = out.lightFace();
            for (int i = 0; i < 4; i++) {
                out.uv(i, Synapheia.u(face, out.x(i), out.z(i)) * 16,
                        Synapheia.v(face, out.y(i), out.z(i)) * 16);
            }
        }
        var normal = out.faceNormal();
        for (int i = 0; i < 4; i++) out.normal(i, normal.x(), normal.y(), normal.z());
    }

    Mesh[] group(String name) {
        Mesh[] group = groups.get(name);
        if (group == null) throw new IllegalArgumentException("Missing furniture part " + name);
        return group;
    }
}

package com.oliver.oikos.client;

import com.oliver.oikos.LightFixture;
import com.oliver.oikos.CofferedCeilingBlock;
import com.oliver.oikos.PanellingBlock;
import com.oliver.oikos.PictureLightBlock;
import com.oliver.oikos.SilkColour;
import com.oliver.oikos.SpotlightMount;
import com.oliver.oikos.SwitchBlock;
import com.oliver.oikos.SwitchLayout;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Function;
import java.util.function.Supplier;

/** Static meshes shared across switch states, extension lengths and panel depths. */
final class LightFixtureModel extends FurnitureModel {
    static final class Library {
        // OIK1 order in tools/lights/fixtures.cjs.
        private static final String[] NAMES = {"dark", "bronze", "antique", "black", "iron", "wax", "wick", "brass",
                "glass", "bulb", "selenephos", "glass_lit", "bulb_lit", "selenephos_lit", "flame", "heart",
                "porcelain", "oyster", "binding", "porcelain_lit", "oyster_lit", "binding_lit",
                "silk_ivory", "silk_ivory_lit", "silk_duck_egg", "silk_duck_egg_lit", "silk_warm_grey", "silk_warm_grey_lit",
                "flame1", "heart1", "flame2", "heart2", "flame3", "heart3", "silver", "black_gloss", "white_gloss"};
        private final FurnitureMeshes.Finish[] finishes = new FurnitureMeshes.Finish[NAMES.length];
        private final TextureAtlasSprite[] silk = new TextureAtlasSprite[2 * SilkColour.values().length];
        private final FurnitureMeshes shapes;
        private final Map<Mesh, List<BakedQuad>> vanilla = new ConcurrentHashMap<>();
        private final Map<Mesh, Mesh> diagonals = new ConcurrentHashMap<>();

        Library(Renderer renderer, Function<String, TextureAtlasSprite> textures, Function<String, TextureAtlasSprite> textiles) {
            PictureLighting.atlasReloaded();
            var solid = renderer.materialFinder().blendMode(BlendMode.SOLID).find();
            var glow = renderer.materialFinder().blendMode(BlendMode.SOLID).emissive(true)
                    .disableDiffuse(true).ambientOcclusion(TriState.FALSE).find();
            // Keep the three animated tip cutouts separate at every distance.
            var tip = renderer.materialFinder().blendMode(BlendMode.CUTOUT).emissive(true)
                    .disableDiffuse(true).ambientOcclusion(TriState.FALSE).find();
            for (int i = 0; i < NAMES.length; i++) {
                String name = NAMES[i];
                TextureAtlasSprite sprite = textures.apply(name);
                var surface = name.startsWith("flame") ? tip
                        : name.endsWith("_lit") || name.startsWith("heart") ? glow : solid;
                if (name.equals("wax")) {
                    PictureLightShader.wax(sprite);
                    surface = renderer.materialFinder().blendMode(BlendMode.SOLID).disableDiffuse(true).find();
                }
                finishes[i] = new FurnitureMeshes.Finish(sprite, surface);
            }
            for (SilkColour colour : SilkColour.values()) {
                silk[2 * colour.ordinal()] = textiles.apply(colour.path(false));
                silk[2 * colour.ordinal() + 1] = textiles.apply(colour.path(true));
            }
            shapes = new FurnitureMeshes(renderer, "/assets/oikos/fixtures/meshes.bin.gz", null, null, finishes);
        }

        private TextureAtlasSprite sprite(int tag) {
            return finishes[tag - FurnitureMeshes.BRASS - 1].sprite();
        }

        // One cut per size/profile and switch state. Keep the Modern inner lining porcelain.
        private TextureAtlasSprite[] shade(LightFixture fixture, String variant) {
            if (!fixture.tableLamp()) return null;
            var property = PictureLightBlock.silkProperty(fixture);
            var colour = SilkColour.IVORY;
            for (String part : variant.split(",")) {
                if (part.startsWith(property.getName() + "=")) {
                    colour = property.getValue(part.substring(property.getName().length() + 1)).orElse(colour);
                    break;
                }
            }
            var result = new TextureAtlasSprite[finishes.length];
            for (int i = 0; i < NAMES.length; i++) {
                result[i] = switch (NAMES[i]) {
                    case "porcelain", "porcelain_lit" -> fixture == LightFixture.GEORGIAN_TABLE
                            ? silk[2 * colour.ordinal()] : null;
                    case "silk_ivory", "silk_ivory_lit", "oyster", "oyster_lit" -> silk[2 * colour.ordinal()];
                    case "binding", "binding_lit" -> silk[2 * colour.ordinal() + 1];
                    default -> null;
                };
            }
            return result;
        }

        // Construct each diagonal part once per atlas reload. Share the
        // fittings across switch states, candle phases and surface heights.
        private Mesh diagonal(Mesh part) {
            return diagonals.computeIfAbsent(part, mesh -> {
                var builder = shapes.renderer.meshBuilder();
                var out = builder.getEmitter();
                float c = (float) Math.sqrt(.5);
                mesh.forEach(q -> {
                    out.copyFrom(q);
                    out.nominalFace(null);
                    for (int i = 0; i < 4; i++) {
                        float x = q.x(i) - .5f, z = q.z(i) - .5f;
                        out.pos(i, .5f + (x - z) * c, q.y(i), .5f + (x + z) * c);
                        float nx = q.normalX(i), nz = q.normalZ(i);
                        out.normal(i, (nx - nz) * c, q.normalY(i), (nx + nz) * c);
                    }
                    out.emit();
                });
                return builder.build();
            });
        }

        private List<BakedQuad> bake(Mesh shape) {
            return vanilla.computeIfAbsent(shape, mesh -> {
                var quads = new ArrayList<BakedQuad>();
                mesh.forEach(q -> quads.add(q.toBakedQuad(sprite(q.tag()))));
                return List.copyOf(quads);
            });
        }
    }

    private final Library library;
    private final Direction front;
    private final Mesh[][] shapes, raised;
    private final Mesh[] stays;
    private final boolean flush;
    private final Mesh spigot, spotBack;
    private final Mesh idle, feet;
    private final boolean desk;
    private final TextureAtlasSprite[] shadeSprites;
    private final Mesh icon;
    private final AtomicReferenceArray<List<BakedQuad>> baked;

    // Only the final flame mesh changes phase. Its sprite animates on the
    // atlas, so there are no block ticks, mesh rebuilds or per-frame draws.
    private static Mesh[][] poses(Mesh[] parts, Mesh[] flames) {
        if (parts == null) return null;
        if (flames == null) return new Mesh[][]{parts};
        var result = new Mesh[flames.length][];
        for (int i = 0; i < flames.length; ++i) {
            result[i] = parts.clone();
            result[i][parts.length - 1] = flames[i];
        }
        return result;
    }

    private int phase(BlockPos pos) {
        return pos == null || shapes.length == 1 ? 0 : CandleFlicker.phase(pos);
    }

    // The mounting plate stays put during the short mechanical click.
    LightFixtureModel(BakedModel fallback, Library library, String id, Direction front, String variant) {
        wrapped = fallback;
        this.library = library;
        desk = false;
        shadeSprites = null;
        raised = null;
        stays = null;
        flush = false;
        boolean item = variant.equals("inventory");
        this.front = front;
        Function<String, Mesh> part = key -> library.shapes.group(id + key)[front.get2DDataValue()];
        spigot = spotBack = null;
        icon = item ? part.apply("/icon") : null;
        idle = item ? null : part.apply("/idle");
        feet = item ? null : part.apply("/feet");
        shapes = poses(item ? new Mesh[]{icon}
                : new Mesh[]{part.apply(""), part.apply(variant.contains("powered=true") ? "/pressed" : "/idle")}, null);
        baked = new AtomicReferenceArray<>(1);
    }

    LightFixtureModel(BakedModel fallback, Library library, LightFixture fixture, Direction front, String variant) {
        boolean item = variant.equals("inventory");
        wrapped = fallback;
        this.library = library;
        this.front = front;
        idle = feet = null;
        shadeSprites = library.shade(fixture, variant);
        flush = !item && fixture.mount == LightFixture.Mount.CEILING && !fixture.spotlight() && !fixture.pendant();
        spotBack = !item && fixture.spotlight()
                ? library.shapes.group("spotlight/back")[Direction.NORTH.get2DDataValue()] : null;
        boolean diagonal = fixture.deskLamp() && variant.contains("diagonal=true");
        Function<String, Mesh> part = key -> {
            var mesh = library.shapes.group(fixture.id + key)[front.get2DDataValue()];
            return diagonal ? library.diagonal(mesh) : mesh;
        };
        Mesh[] regular, recessed = null, flames = null;
        // Only the lowest block contains a light source. Moving the shade
        // down reuses the original body and replaces the canopy with a hub.
        if (item) {
            regular = new Mesh[]{part.apply("/icon")};
        } else if (fixture.pendant() && variant.contains("part=top")) {
            regular = new Mesh[]{part.apply("/canopy"), part.apply("/top")};
            recessed = new Mesh[]{part.apply("/raised_canopy"), part.apply("/raised_top")};
        } else if (fixture.pendant() && variant.contains("part=rod")) {
            regular = new Mesh[]{part.apply("/rod")};
        } else {
            boolean large = variant.contains("size=large");
            String profile = (variant.contains("size=grand") ? "/grand" : large ? "/large" : "")
                    + (variant.contains("shade=round") ? "/round" : "");
            String lit = variant.contains("lit=true") ? "/on" : "/off";
            Mesh body = part.apply(profile), shade = part.apply(profile + lit);
            if (fixture.flames != null && lit.equals("/on")) {
                flames = new Mesh[]{shade, part.apply(profile + "/on1"), part.apply(profile + "/on2"),
                        part.apply(profile + "/on3")};
            }
            if (fixture.pendant()) {
                boolean bottom = variant.contains("part=bottom");
                regular = new Mesh[]{part.apply(bottom ? "/bottom" : "/canopy"), part.apply(profile + "/stays"), body, shade};
                if (!bottom) recessed = new Mesh[]{part.apply("/raised_canopy"), part.apply(profile + "/raised_stays"), body, shade};
            } else {
                regular = new Mesh[]{body, shade};
                if (fixture.mount == LightFixture.Mount.CEILING && !large && !fixture.spotlight()) {
                    recessed = new Mesh[]{part.apply("/raised"), part.apply("/raised" + lit)};
                }
            }
        }
        shapes = poses(regular, flames);
        raised = poses(recessed, flames);
        if (raised != null && fixture.pendant()) {
            String path = variant.contains("part=top") ? "/raised_top_"
                    : (variant.contains("size=large") ? "/large" : "") + "/raised_stays_";
            stays = new Mesh[8];
            for (int n = 1; n < 8; n++) stays[n] = part.apply(path + (int)(64 * CofferedCeilingBlock.deck(n)));
        } else stays = null;
        baked = new AtomicReferenceArray<>(shapes.length * (raised == null ? 1 : 2));
        desk = !item && fixture.mount == LightFixture.Mount.DESK;
        spigot = !item && fixture.mount == LightFixture.Mount.WALL ? part.apply("/spigot") : null;
        icon = item ? regular[0] : null;
    }

    @Override
    public boolean isVanillaAdapter() {
        return icon != null;
    }

    @Override
    public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
        if (shadeSprites != null) draw(icon, 0, 0, 0, context.getEmitter(), null);
        else for (Mesh shape : shapes[0]) shape.outputTo(context.getEmitter());
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos,
                               Supplier<RandomSource> random, RenderContext context) {
        QuadEmitter out = context.getEmitter();
        if (spotBack != null) {
            double rise = SpotlightMount.rise(world, pos);
            if (rise > 0) {
                drawSpotlight(rise, out, null);
                return;
            }
        }
        int layers = mountLayers(world, state, pos);
        if (bank(state)) drawBank(world, state, pos, layers, out, null);
        else if (layers != 0) onLayers(world, state, pos, layers, out, null);
        else {
            int coffer = flush || stays != null ? PictureLightBlock.cofferLayers(world, pos) : 0;
            if (coffer > 0 && coffer < 8) {
                drawCoffer(coffer, pos, out, null);
                return;
            }
            var parts = raised != null && coffer == 8 ? raised : shapes;
            for (Mesh shape : parts[phase(pos)]) {
                if (shadeSprites != null && shape != shapes[0][0]) draw(shape, 0, 0, 0, out, null);
                else shape.outputTo(out);
            }
        }
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        if (side != null) return List.of();
        if (icon != null && shadeSprites == null) return library.bake(icon);
        var terrain = SodiumTerrain.current();
        if (spotBack != null && terrain != null) {
            double rise = SpotlightMount.rise(terrain.world, terrain.pos);
            if (rise > 0) {
                var result = new SodiumTerrain.Quads(terrain, 64);
                drawSpotlight(rise, result.editor(library.shapes.renderer), result);
                return result;
            }
        }
        int layers = terrain == null ? 0 : mountLayers(terrain.world, state, terrain.pos);
        if (layers != 0 || bank(state)) {
            var result = new SodiumTerrain.Quads(terrain, 2200);
            var out = result.editor(library.shapes.renderer);
            if (bank(state)) drawBank(terrain == null ? null : terrain.world, state,
                    terrain == null ? null : terrain.pos, layers, out, result);
            else onLayers(terrain.world, state, terrain.pos, layers, out, result);
            return result;
        }
        int coffer = terrain != null && (flush || stays != null) ? PictureLightBlock.cofferLayers(terrain.world, terrain.pos) : 0;
        if (coffer > 0 && coffer < 8) {
            var result = new SodiumTerrain.Quads(terrain, 2200);
            drawCoffer(coffer, terrain.pos, result.editor(library.shapes.renderer), result);
            return result;
        }
        boolean lift = raised != null && coffer == 8;
        int phase = phase(terrain == null ? null : terrain.pos);
        int index = phase + (lift ? shapes.length : 0);
        var cached = baked.get(index);
        if (cached == null) {
            var quads = new SodiumTerrain.Quads(null, 512);
            for (Mesh shape : (lift ? raised : shapes)[phase]) {
                if (shadeSprites != null && (icon != null || shape != shapes[0][0])) {
                    draw(shape, 0, 0, 0, quads.editor(library.shapes.renderer), quads);
                } else quads.addAll(library.bake(shape));
            }
            cached = List.copyOf(quads);
            baked.set(index, cached);
        }
        return cached;
    }

    private void drawCoffer(int layers, BlockPos pos, QuadEmitter out, SodiumTerrain.Quads result) {
        if (flush) {
            float rise = (float) PictureLightBlock.flushRise(layers, raised == null);
            for (var part : shapes[0]) draw(part, 0, 0, 0, 0, rise, out, result);
            return;
        }
        // Only the rose moves. Longer stays meet the same hub or bowl,
        // including the uppermost section of a multi-block suspension.
        var parts = raised[phase(pos)];
        float rise = (float) (CofferedCeilingBlock.deck(layers) - CofferedCeilingBlock.RECESS);
        draw(parts[0], 0, 0, 0, 0, rise, out, result);
        for (int i = 1; i < parts.length; i++) {
            var part = i == 1 ? stays[layers] : parts[i];
            if (result == null) part.outputTo(out);
            else result.addAll(library.bake(part));
        }
    }

    private void drawSpotlight(double lift, QuadEmitter out, SodiumTerrain.Quads result) {
        float rise = (float) lift;
        for (var part : shapes[0]) draw(part, 0, 0, 0, 0, rise, out, result);
        // Byzantine petals hold the rim a little below the recessed centre.
        // Stretch only the sleeve between the fitting and the stone deck.
        float height = (float) SpotlightMount.backing(lift);
        if (height <= 0) return;
        spotBack.forEach(q -> {
            out.copyFrom(q);
            for (int i = 0; i < 4; i++)
                out.pos(i, q.x(i), 1 + rise + (q.y(i) - 1) * 64 * height, q.z(i));
            if (result == null) out.emit();
            else result.add(out, library.sprite(q.tag()));
        });
    }

    private boolean bank(BlockState state) {
        return idle != null && state != null && state.getValue(SwitchBlock.COUNT) > 1;
    }

    private void drawBank(BlockAndTintGetter world, BlockState state, BlockPos pos, int layers, QuadEmitter out,
                          SodiumTerrain.Quads result) {
        int count = state.getValue(SwitchBlock.COUNT);
        float inset = layers > 0 ? (float) PictureLightBlock.inset(world, pos, state) : 0;
        for (int i = 0; i < count; i++) {
            float right = SwitchLayout.x(count, i) / 64f, up = SwitchLayout.y(count, i) / 64f;
            if (layers > 0) {
                float depth = PanellingMeshes.woodRecess(8.2f, layers) + .03f / 64;
                draw(feet, inset, depth, 0, right, up, out, result);
            }
            draw(shapes[0][0], inset, 0, 0, right, up, out, result);
            draw(state.getValue(SwitchBlock.KEY) == i ? shapes[0][1] : idle, inset, 0, 0, right, up, out, result);
        }
    }

    private int mountLayers(BlockAndTintGetter world, BlockState state, BlockPos pos) {
        if (world == null || state == null) return 0;
        if (desk) return PictureLightBlock.deskDrop64(world, pos);
        if (spigot == null && !(state.getBlock() instanceof SwitchBlock)) return 0;
        var wall = world.getBlockState(pos.relative(front.getOpposite()));
        if (PanellingBlock.panelFace(wall, front) != null) return wall.getValue(PanellingBlock.LAYERS);
        // A projected light still needs the transform but has no panel spigot.
        return spigot != null && (state.getValue(PictureLightBlock.OFFSET) != 0
                || PictureLightBlock.extension(state) != 0) ? -1 : 0;
    }

    private void onLayers(BlockAndTintGetter world, BlockState state, BlockPos pos, int layers, QuadEmitter out,
                         SodiumTerrain.Quads result) {
        if (desk) {
            for (Mesh shape : shapes[phase(pos)]) draw(shape, layers / 64f, 0, 0, out, result);
            return;
        }
        float inset = (float) PictureLightBlock.inset(world, pos, state);
        // A plate seated at the exact layer boundary bridges a narrowed
        // panel on feet. Other single switches sit in the carved field.
        var support = feet != null && inset == (8 - layers) / 8f ? feet : spigot;
        if (support != null && layers > 0) {
            float depth = PanellingMeshes.woodRecess(8.2f, layers) + .03f / 64;
            draw(support, inset, depth, 0, out, result);
        }
        float extension = (float) PictureLightBlock.extension(state);
        for (Mesh shape : shapes[phase(pos)]) draw(shape, inset, 0, extension, out, result);
    }

    private void draw(Mesh shape, float inset, float depth, float extension, QuadEmitter out, SodiumTerrain.Quads result) {
        draw(shape, inset, depth, extension, 0, 0, out, result);
    }

    private void draw(Mesh shape, float inset, float depth, float extension, float right, float up,
                      QuadEmitter out, SodiumTerrain.Quads result) {
        int dx = desk ? 0 : front.getStepX(), dz = desk ? 0 : front.getStepZ();
        float drop = desk ? inset : 0;
        shape.forEach(q -> {
            out.copyFrom(q);
            for (int i = 0; i < 4; i++) {
                float shift = inset;
                if (extension != 0 && .5f + (q.x(i)-.5f)*dx + (q.z(i)-.5f)*dz > 9f/64) shift -= extension;
                // Stretch just the rear edge of the spigot, preserving the
                // face of the plate and the proportions of its cast detail.
                if (depth > 0 && .5f + (q.x(i)-.5f)*dx + (q.z(i)-.5f)*dz < 0) shift += depth - 1f/64;
                out.pos(i, q.x(i) - dx*shift + dz*right, q.y(i) - drop + up, q.z(i) - dz*shift - dx*right);
            }
            TextureAtlasSprite original = library.sprite(q.tag());
            TextureAtlasSprite silk = shadeSprites == null ? null : shadeSprites[q.tag() - FurnitureMeshes.BRASS - 1];
            if (silk != null) SilkSprites.remap(q, out, original, silk);
            if (result == null) out.emit();
            else result.add(out, silk == null ? original : silk);
        });
    }
}

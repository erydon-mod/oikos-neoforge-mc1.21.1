package com.oliver.oikos.client;

import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.renderer.v1.model.SpriteFinder;
import net.fabricmc.fabric.impl.client.indigo.renderer.mesh.EncodingFormat;
import net.fabricmc.fabric.impl.client.indigo.renderer.mesh.MutableQuadViewImpl;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;

import java.util.ArrayList;
import java.util.List;

/**
 * Position and mesh storage for offline draws such as the room and mirror
 * previews. Live chunk rendering uses the native Fabric renderer directly.
 */
public final class SodiumTerrain {
    private static final ThreadLocal<SodiumTerrain> ACTIVE = new ThreadLocal<>();

    final BlockAndTintGetter world;
    final BlockPos pos;
    final List<BakedQuad> glass = new ArrayList<>();
    boolean translucent;
    private final Scratch scratch;
    private int used;

    // Only Sodium's synchronous renderModel call may borrow these arrays.
    // It copies the vertices into the chunk buffers before the worker moves
    // on to the next block. Never share this storage with a cached model,
    // a separate worker, an item or a positionless preview.
    public static final class Scratch {
        private final int[][] data = new int[3600][]; // Includes the 3,546-face Georgian armchair. Allocate rows on demand.
        private QuadEmitter editor;
    }

    static final class Quads extends ArrayList<BakedQuad> {
        private final SodiumTerrain terrain;

        Quads(SodiumTerrain terrain, int capacity) {
            super(capacity);
            this.terrain = terrain;
        }

        // copyFrom fully overwrites this editor. No vertices are emitted to
        // its builder, so one is sufficient even for a whole wall of panels.
        QuadEmitter editor(Renderer renderer) {
            if (terrain == null || terrain.scratch == null) return renderer.meshBuilder().getEmitter();
            var scratch = terrain.scratch;
            if (scratch.editor == null) scratch.editor = renderer.meshBuilder().getEmitter();
            return scratch.editor;
        }

        void add(QuadView q, TextureAtlasSprite sprite) {
            if (terrain == null || terrain.scratch == null || terrain.used >= terrain.scratch.data.length) {
                add(q.toBakedQuad(sprite));
                return;
            }
            // Same conversion as QuadView.toBakedQuad, with room reserved
            // until *both* render passes for the block have returned.
            int index = terrain.used++;
            int[][] data = terrain.scratch.data;
            if (data[index] == null) data[index] = new int[QuadView.VANILLA_QUAD_STRIDE];
            q.toVanilla(data[index], 0);
            add(new BakedQuad(data[index], q.material().disableColorIndex() ? -1 : q.colorIndex(),
                    q.lightFace(), sprite, !q.material().disableDiffuse()));
        }
    }

    // On this exact compatibility path Oikos bakes with Indigo. Stream
    // shelf meshes into the vanilla list instead of copying a packed mesh
    // for every block. The finder and list live for just this emission.
    static final class ShelfEmitter extends MutableQuadViewImpl {
        private final SpriteFinder finder;
        private final Quads result;
        private final int hidden;

        ShelfEmitter(SpriteFinder finder, Quads result, int hidden) {
            this.finder = finder;
            this.result = result;
            this.hidden = hidden;
            data = new int[EncodingFormat.TOTAL_STRIDE];
            clear();
        }

        @Override
        public void emitDirectly() {
            var side = cullFace();
            if (side == null || (hidden & (1 << side.get3DDataValue())) == 0) result.add(this, finder.find(this));
        }
    }

    public SodiumTerrain(BlockAndTintGetter world, BlockPos pos) {
        this(world, pos, null);
    }

    public SodiumTerrain(BlockAndTintGetter world, BlockPos pos, Scratch scratch) {
        this.scratch = scratch;
        this.world = world;
        this.pos = pos;
    }

    public static boolean furniture(BakedModel model) {
        return model instanceof TableModel || model instanceof ChairModel || model instanceof CabinetModel || model instanceof PanellingModel || model instanceof PanelDoorModel
                || model instanceof BookshelfModel || model instanceof OpenDoorModel || model instanceof PictureLightModel
                || model instanceof LightFixtureModel || model instanceof PolishedModel || model instanceof CofferModel
                || model instanceof JoineryModel || model instanceof CorniceModel || model instanceof BedroomModel || model instanceof SofaModel
                || model instanceof RailingModel || model instanceof WineRackModel || model instanceof BathroomModel
                || model instanceof WindowModel || model instanceof SpiralStairModel;
    }

    // A room preview needs the same world-aware quads but does not install
    // a terrain renderer or change which mesh path the game uses.
    boolean preview;

    void preview(Runnable draw) {
        preview = true;
        var previous = ACTIVE.get();
        ACTIVE.set(this);
        try {
            draw.run();
        } finally {
            preview = false;
            if (previous == null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    static SodiumTerrain current() {
        return ACTIVE.get();
    }

    public static boolean glassPass() {
        var active = current();
        return active != null && active.translucent;
    }

    // Sodium batches by face. Putting the entire case in the translucent
    // layer lets panes write depth before the back and contents are drawn.
    public void render(Runnable draw) {
        ACTIVE.set(this);
        try {
            draw.run();
            if (!glass.isEmpty()) {
                translucent = true;
                draw.run();
            }
        } finally {
            ACTIVE.remove();
        }
    }
}

package com.oliver.oikos.client;

import com.google.gson.Gson;
import com.oliver.oikos.Oikos;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.oliver.oikos.client.BookshelfDoorPreviewTest.render;
import static com.oliver.oikos.client.BookshelfPreviewTest.*;
import static org.junit.jupiter.api.Assertions.*;

/** Export the actual Indigo vertices for tools/parquet/border_preview.py. */
class FloorInlayPreviewTest {
    private static BlockState inlay(String style, String shape) {
        return Oikos.INLAID.get("oak_polished_" + style + "_" + shape).block().defaultBlockState();
    }

    @Test void landingsAndTreadsShareOneMotifAndHerringboneNeedsNoInnerRail() throws IOException {
        var scenes = new LinkedHashMap<String, List<Object>>();
        withAtlas(atlas -> {
            for (var style : List.of("gothic", "georgian", "modern")) {
                var flight = new LinkedHashMap<BlockPos, BlockState>();
                var landing = inlay(style, "block");
                var step = inlay(style, "stairs").setValue(StairBlock.FACING, Direction.NORTH);
                flight.put(new BlockPos(0,3,0), landing);
                for (int z = 1; z <= 3; z++) flight.put(new BlockPos(0,4-z,z), step);
                flight.put(new BlockPos(0,0,4), landing);
                scenes.put(style, capture(atlas, flight, false));
            }
            var frame = new LinkedHashMap<BlockPos, BlockState>();
            var single = new LinkedHashMap<BlockPos, BlockState>();
            var plain = Oikos.PARQUET.get("oak_herringbone_block").defaultBlockState();
            var inbuilt = Oikos.INLAID.get("oak_herringbone_gothic_block").block().defaultBlockState();
            for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
                boolean edge = x == 0 || x == 4 || z == 0 || z == 4;
                frame.put(new BlockPos(x,0,z), edge ? inlay("gothic", "block") : plain);
                single.put(new BlockPos(x,0,z), inbuilt);
            }
            var top = capture(atlas, frame, true);
            var gson = new Gson();
            assertEquals(gson.toJsonTree(capture(atlas, single, true)), gson.toJsonTree(top),
                    "Both floors must emit the same grain, border and UVs including all four corners");
            scenes.put("frame", top);
        });
        Files.writeString(Path.of("inlay-stairs.json"), new Gson().toJson(scenes));
    }

    private static List<Object> capture(TextureAtlasSprite[] atlas, Map<BlockPos, BlockState> world, boolean frame) {
        var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
        var paths = new ArrayList<String>();
        var quads = new ArrayList<Object>();
        var base = bake("oak_polished_block", Direction.NORTH, atlas[0]);
        world.forEach((pos,state) -> {
            var model = models.wrap(base, BlockModelShaper.stateToModelLocation(state), null, id -> {
                paths.add(id.texture().getPath());
                return atlas[paths.size()-1];
            });
            int x = pos.getX(), z = pos.getZ();
            int expected = frame ? frameTile(x, z) : z == 0 ? 12 : z == 4 ? 36 : 24;
            int[] treadOverlays = {0};
            render(world,pos,model).forEach(q -> {
                if (frame && q.lightFace() != Direction.UP) return;
                int slot = (int)((q.u(0)+q.u(1)+q.u(2)+q.u(3))*SLOTS/4);
                String path = paths.get(slot);
                boolean overlay = path.startsWith("block/inlay/");
                if (q.lightFace() == Direction.UP) {
                    if (overlay) {
                        assertTrue(path.endsWith("/" + expected), pos + " got " + path);
                        treadOverlays[0]++;
                    } else {
                        if (frame) assertTrue(path.startsWith("block/oak_herringbone/"), pos + " got " + path);
                        assertTrue(path.endsWith("/" + Synapheia.repeatTileIndex(x,pos.getY(),z,Direction.UP)));
                    }
                }
                var vertices = new float[4][];
                for (int i = 0; i < 4; i++) {
                    float u = q.u(i)*SLOTS - slot, v = q.v(i);
                    assertEquals(Synapheia.u(q.lightFace(), q.x(i), q.z(i)), u, .0001f);
                    assertEquals(Synapheia.v(q.lightFace(), q.y(i), q.z(i)), v, .0001f);
                    vertices[i] = new float[]{x+q.x(i), pos.getY()+q.y(i), z+q.z(i), u, v};
                }
                quads.add(List.of(path,vertices));
            });
            assertEquals(expected == 26 ? 0 : state.getBlock() instanceof StairBlock ? 2 : 1, treadOverlays[0]);
        });
        return quads;
    }

    private static int frameTile(int x, int z) {
        if (z == 0) return x == 0 ? 13 : x == 4 ? 15 : 14;
        if (z == 4) return x == 0 ? 37 : x == 4 ? 39 : 38;
        return x == 0 ? 25 : x == 4 ? 27 : 26;
    }
}

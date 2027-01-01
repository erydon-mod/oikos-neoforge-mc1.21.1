package com.oliver.oikos.client;

import com.google.gson.Gson;
import com.oliver.oikos.Oikos;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.oliver.oikos.SpiralStairBlock.*;
import static com.oliver.oikos.client.BookshelfDoorPreviewTest.render;
import static com.oliver.oikos.client.BookshelfPreviewTest.*;
import static org.junit.jupiter.api.Assertions.*;

class SpiralStairModelTest {
    private static final BlockPos P = new BlockPos(16, 64, -17);

    @Test void allRotationsRespectTheWorldGrainAcrossChunkBoundaries() throws IOException {
        var drawings = new LinkedHashMap<String,List<float[]>>();
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            for (var spiral : Oikos.SPIRALS.values()) {
                var fallback = bake(spiral.path(), Direction.NORTH, sprites[0]);
                var rows = new ArrayList<float[]>();
                var first = switch (spiral.wood()) {
                    case "oak" -> Direction.WEST;
                    case "walnut" -> Direction.NORTH;
                    default -> Direction.SOUTH;
                };
                for (var state : spiral.getStateDefinition().getPossibleStates()) {
                    int y = (state.getValue(FACING).get2DDataValue() - first.get2DDataValue()) & 3;
                    var pos = P.above(y);
                    var model = models.wrap(fallback, BlockModelShaper.stateToModelLocation(state), null, id -> {
                        var path = id.texture().getPath().split("/");
                        return sprites[timberOffset(path[1]) + Integer.parseInt(path[2])];
                    });
                    assertTrue(SodiumTerrain.furniture(model));
                    var mesh = render(Map.of(pos, state), pos, model);
                    var slots = new ArrayList<Integer>();
                    mesh.forEach(q -> {
                        assertEquals(1, q.faceNormal().length(), .01);
                        var face = q.lightFace();
                        int dx=(int)Math.floor((q.x(0)+q.x(1)+q.x(2)+q.x(3))/4);
                        int dy=(int)Math.floor((q.y(0)+q.y(1)+q.y(2)+q.y(3))/4);
                        int dz=(int)Math.floor((q.z(0)+q.z(1)+q.z(2)+q.z(3))/4);
                        int tile=Synapheia.repeatTileIndex(pos.getX()+dx,pos.getY()+dy,pos.getZ()+dz,face);
                        int slot=timberOffset(spiral.wood())+tile;
                        slots.add(slot);
                        var row = new float[22];
                        row[1]=tile;
                        for (int i=0; i<4; i++) {
                            var u=q.u(i)*SLOTS-slot;
                            var v=q.v(i);
                            assertEquals(Synapheia.u(face,q.x(i)-dx,q.z(i)-dz),u,.002);
                            assertEquals(Synapheia.v(face,q.y(i)-dy,q.z(i)-dz),v,.002);
                            int k=2+5*i;
                            row[k]=q.x(i); row[k+1]=q.y(i)+y; row[k+2]=q.z(i);
                            row[k+3]=16*u; row[k+4]=16*v;
                        }
                        if (state.getValue(CAP)==(y==3)) rows.add(row);
                    });
                    assertEquals(state.getValue(CAP) ? 193 : 154,slots.size());
                    var terrain = new SodiumTerrain(null,pos,new SodiumTerrain.Scratch());
                    terrain.preview(() -> {
                        var list = model.getQuads(state, null, null);
                        assertEquals(slots.size(), list.size());
                        for (int i=0;i<list.size();i++) assertSame(sprites[slots.get(i)], list.get(i).getSprite());
                    });
                }
                drawings.put(spiral.wood(),rows);
            }
        });
        Files.writeString(Path.of("spiral-stairs.json"),new Gson().toJson(drawings));
    }

    @Test void diagonalTreadAndLandingCanBePickedAcrossAChunkCorner() {
        withAtlas(ignored -> {
            var scene = new RailingSectionsTest.Scene();
            var spiral = Oikos.SPIRALS.values().iterator().next().defaultBlockState().setValue(FACING, Direction.WEST);
            try {
                // These are the authored tread surfaces, including the
                // fractional separation from the exact quarter-step collision.
                record Aim(double x, double z, boolean cap, double height) {}
                for (var aim : List.of(new Aim(-.35,1.35,false,12.01/16),
                        new Aim(-.70,1.10,false,1), new Aim(-.35,-.35,true,15.99/16))) {
                    scene.cells.put(P,spiral.setValue(CAP,aim.cap));
                    RailingSections.mark(scene,P);
                    var from = Vec3.atLowerCornerOf(P).add(aim.x,2,aim.z);
                    var to = from.add(0,-3,0);
                    var hit = DoorTargeting.pick(scene,from,BlockHitResult.miss(to,Direction.DOWN,BlockPos.containing(to)),null);
                    assertEquals(HitResult.Type.BLOCK,hit.getType());
                    assertEquals(P,hit.getBlockPos());
                    assertEquals(Direction.UP,hit.getDirection());
                    assertEquals(aim.height,hit.getLocation().y - P.getY(),1e-7);
                    var packet=DoorTargeting.interactionHit(scene,hit);
                    assertEquals(P,packet.getBlockPos());
                    assertEquals(P.getX(), packet.getLocation().x);
                }
            } finally {
                RailingSections.use(null);
            }
        });
    }
}

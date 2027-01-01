package com.oliver.oikos.client;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.oliver.oikos.JoineryBlock;
import com.oliver.oikos.LightFixture;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.PanelDoorBlock;
import com.oliver.oikos.PanellingBlock;
import com.oliver.oikos.PanellingBlock.Part;
import com.oliver.oikos.PictureLightBlock;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.BlockGetter;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.DoubleSummaryStatistics;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import static com.oliver.oikos.BookshelfDoorBlock.*;
import static com.oliver.oikos.client.BookshelfPreviewTest.*;
import static com.oliver.oikos.client.BookshelfDoorPreviewTest.render;
import static org.junit.jupiter.api.Assertions.*;

class PanelDoorModelTest {
    private static class Decorator extends ForwardingBakedModel {
        Decorator(BakedModel model) { wrapped = model; }
    }

    @Test void wrappedDoorKeepsSwingThroughCarvingUpdatesAndReversesAtItsCurrentAngle() {
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var door = Oikos.PANEL_DOORS.get(0);
            var state = door.defaultBlockState().setValue(PanelDoorBlock.OFFSET, PanelDoorBlock.Mount.ARCH);
            var open = state.setValue(OPEN, true);
            var model = models.wrap(bake(door.path(), Direction.NORTH, sprites[0]),
                    BlockModelShaper.stateToModelLocation(open), null, texture -> sprites[0]);
            var nested = new Decorator(new Decorator(model));
            var pos = BlockPos.ZERO;
            var opening = DoorAnimations.motion(pos, state, open, null, 20, s -> nested);
            assertNotNull(opening);
            assertSame(model, opening.model);
            assertSame(opening.model, DoorAnimations.hingeModel(new Decorator(nested)));
            assertEquals(.5f, opening.swing.progress(23,.5f));
            assertTrue(opening.swing.done(27));
            // The front left hinge stays put while the latch travels through 45 degrees.
            var stack = new PoseStack();
            PanelDoorModel.pose(stack, state, LEFT | RIGHT, opening.swing.progress(23,.5f), 0, 4, PanelDoorBlock.Mount.ARCH.depth, 0);
            float pivot = PanelDoorBlock.Mount.ARCH.depth - PanelDoorBlock.THICKNESS/2f;
            var latch = stack.last().pose().transformPosition(4/64f, 0, pivot/64f, new Vector3f());
            assertEquals((60-56/Math.sqrt(2))/64, latch.x, .00001);
            assertEquals((pivot-56/Math.sqrt(2))/64, latch.z, .00001);
            var joined = open.setValue(PanellingBlock.PART, PanellingBlock.Part.BOTTOM);
            var continued = DoorAnimations.motion(pos, open, joined, opening.swing, 23, s -> nested);
            assertSame(opening.swing, continued.swing);
            assertSame(joined, continued.target);
            var closing = DoorAnimations.motion(pos, joined, joined.setValue(OPEN,false), continued.swing, 24, s -> nested);
            assertEquals(opening.swing.progress(24,0), closing.swing.progress(24,0));
            assertTrue(closing.swing.done(28));
            assertNull(DoorAnimations.motion(pos, open, joined, null, 23, s -> nested));
            assertNull(DoorAnimations.motion(pos, open, open.cycle(PanelDoorBlock.OFFSET), opening.swing, 23, s -> nested));
        });
    }

    private static PanelDoorModel model(OikosClient.Models models, TextureAtlasSprite[] sprites, BlockState state, BakedModel fallback) {
        return assertInstanceOf(PanelDoorModel.class, models.wrap(fallback, BlockModelShaper.stateToModelLocation(state),
                null, texture -> {
                    String path = texture.texture().getPath();
                    if (path.endsWith("brass")) return sprites[BRASS];
                    var fields = path.split("/");
                    return sprites[36 * Oikos.WOODS.indexOf(fields[1]) + Integer.parseInt(fields[2])];
                }));
    }

    @Test void archAlignsTheTimberWithTheOpeningAndLetsHandlesProject() {
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var origin = new BlockPos(0, 65, 15);
            var mount = PanelDoorBlock.Mount.ARCH;
            for (var door : Oikos.PANEL_DOORS) {
                var fallback = bake(door.path(), Direction.NORTH, sprites[0]);
                for (var face : Direction.Plane.HORIZONTAL) {
                    var state = door.defaultBlockState().setValue(FACING,face).setValue(PanelDoorBlock.OFFSET,mount);
                    var model = model(models,sprites,state,fallback);
                    for (var parts : List.of(List.of(Part.SINGLE),List.of(Part.BOTTOM,Part.TOP),
                            List.of(Part.DADO,Part.EXTRA,Part.MIDDLE,Part.CROWN))) {
                        int width = parts.size() == 1 ? 1 : 3;
                        var wall = new HashMap<BlockPos,BlockState>();
                        for (int x=0; x<width; x++) for (int y=0; y<parts.size(); y++) {
                            wall.put(origin.relative(face.getClockWise(),x).above(y),state.setValue(PanellingBlock.PART,parts.get(y)));
                        }
                        for (int x=0; x<width; x++) {
                            var pos = origin.relative(face.getClockWise(),x);
                            float[] extent = new float[5];
                            float[] hardware = {128,0};
                            float[] board = {128};
                            int[] levelGrips = {0};
                            for (int y=0; y<parts.size(); y++) {
                                render(wall,pos.above(y),model).forEach(q -> {
                                    // Indigo stores each component of the face normal in a signed byte.
                                    assertEquals(1, q.faceNormal().length(), Math.sqrt(3)/127);
                                    int slot = (int) ((q.u(0)+q.u(1)+q.u(2)+q.u(3))*SLOTS/4);
                                    if (q.tag() == FurnitureMeshes.BRASS) {
                                        assertEquals(BRASS,slot);
                                        // A level upper edge must run from neck to tip on each face.
                                        if (door.style().equals("modern") && q.lightFace() == Direction.UP) {
                                            float span = (q.x(2)-q.x(0))*face.getStepZ() - (q.z(2)-q.z(0))*face.getStepX();
                                            if (Math.abs(span) > 8/64f && q.y(0) == q.y(1)
                                                    && q.y(0) == q.y(2) && q.y(0) == q.y(3)) {
                                                float side = (q.x(0)-.5f)*face.getStepX() + (q.z(0)-.5f)*face.getStepZ();
                                                levelGrips[0] |= side > .5f-mount.depth/64f ? 1 : 2;
                                            }
                                        }
                                    }
                                    else {
                                        String timber = q.tag() == FurnitureMeshes.INLAY ? Oikos.inlayWood(door.wood()) : door.wood();
                                        assertEquals(Oikos.WOODS.indexOf(timber),slot/36);
                                    }
                                    for (int i=0; i<4; i++) {
                                        float depth = 64*(.5f-face.getStepX()*(q.x(i)-.5f)-face.getStepZ()*(q.z(i)-.5f));
                                        if (q.tag() == FurnitureMeshes.WOOD) board[0] = Math.min(board[0],depth);
                                        if (q.tag() != FurnitureMeshes.BRASS) assertTrue(depth >= 64 && depth < 128,
                                                () -> state+" at "+depth+"/64");
                                        extent[q.tag()] = Math.max(extent[q.tag()], Math.abs(depth-mount.depth));
                                        if (q.tag() == FurnitureMeshes.BRASS) {
                                            hardware[0] = Math.min(hardware[0],depth);
                                            hardware[1] = Math.max(hardware[1],depth);
                                        }
                                    }
                                });
                            }
                            if (x == 0 || x == width-1) {
                                assertEquals(6.25,extent[FurnitureMeshes.WOOD],.001,"Trim sits behind the front face");
                                assertEquals(2*mount.depth,hardware[0]+hardware[1],.001,"Grip on both faces");
                                assertEquals(59.13,hardware[0],.002,"Handles project beyond the timber");
                                if (door.style().equals("modern")) assertEquals(3,levelGrips[0],"Level bar on both faces");
                            } else assertEquals(0,extent[FurnitureMeshes.BRASS]);
                            assertEquals(64.0625,board[0],.001,"Timber flush with the arch within one millimetre");
                            assertEquals(!door.style().equals("modern"),extent[FurnitureMeshes.INLAY]>0);
                        }
                    }
                }
            }
        });
    }

    @Test void projectingGeorgianArchLeavesTheCurveVisibleWithAnyDoorStyle() {
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var origin = new BlockPos(-16,65,15);
            var arch = (com.oliver.oikos.JoineryBlock) Oikos.JOINERY.get("oak_georgian_arch");
            for (var door : Oikos.PANEL_DOORS) {
                var fallback = bake(door.path(), Direction.NORTH, sprites[0]);
                for (var front : Direction.Plane.HORIZONTAL) {
                    var state = door.defaultBlockState().setValue(FACING,front).setValue(PanelDoorBlock.OFFSET,PanelDoorBlock.Mount.ARCH)
                            .setValue(PanellingBlock.PART,Part.TOP);
                    var model = model(models,sprites,state,fallback);
                    var wall = new HashMap<BlockPos,BlockState>();
                    var other = origin.relative(front.getCounterClockWise());
                    wall.put(origin,state);
                    wall.put(other,state);
                    wall.put(origin.below(),state.setValue(PanellingBlock.PART, Part.BOTTOM));
                    wall.put(origin.relative(front.getOpposite()), arch.getStateDefinition().getPossibleStates().stream()
                            .filter(s -> s.getValue(FACING) == front && arch.index(s) == 3).findFirst().orElseThrow());
                    float[] bounds = {128,0};
                    int[] capped = {0};
                    render(wall,origin,model).forEach(q -> {
                        assertTrue(q.faceNormal().isFinite());
                        if (q.faceNormal().y() > .2f && q.faceNormal().y() < .995f && q.y(0) > .6f
                                && q.tag() == FurnitureMeshes.WOOD) capped[0]++;
                        for (int i=0; i<4; i++) {
                            float x = q.x(i)-.5f, z = q.z(i)-.5f;
                            float across = 64*(.5f+front.getStepZ()*x-front.getStepX()*z);
                            float depth = 64*(.5f-front.getStepX()*x-front.getStepZ()*z);
                            if (q.tag() == FurnitureMeshes.WOOD) bounds[0] = Math.min(bounds[0],depth);
                            if (across < 16) assertTrue(q.y(i) < .55f, "Leave the spring of the arch exposed");
                            bounds[1] = Math.max(bounds[1], q.y(i)*64);
                        }
                    });
                    assertTrue(capped[0] >= 2, "Close the cut timber along the curve");
                    assertEquals(60.0625,bounds[0],.001);
                    assertTrue(bounds[1] > 56 && bounds[1] < 60, "The top should meet the crown");
                }
            }
        });
    }

    // Read the generated section table, including the empty cells under the crown.
    // Section numbers can change when another span gets its own mesh.
    private record ArchTable(int limit, int[] lookup) {
        int section(int width, int height, int x, int row) {
            return lookup[2 * ((((width-1)*limit + height-1)*limit + x)*limit + row)];
        }
    }

    private static Map<String, ArchTable> archTables() throws IOException {
        var resource = PanelDoorModelTest.class.getResourceAsStream("/assets/oikos/joinery/sections.json.gz");
        try (var reader = new InputStreamReader(new GZIPInputStream(resource), StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader, new TypeToken<Map<String, ArchTable>>() {}.getType());
        }
    }

    private static HashMap<BlockPos,BlockState> fittedWall(ArchTable table, PanelDoorBlock door,
                                                          Direction front, BlockPos base, int width) {
        return fittedWall(table,door,front,base,width,door.style(),front,
                List.of(Part.DADO,Part.EXTRA,Part.EXTRA,Part.MIDDLE,Part.CROWN));
    }

    private static HashMap<BlockPos,BlockState> fittedWall(ArchTable table, PanelDoorBlock door,
            Direction front, BlockPos base, int width, String archStyle, Direction archFront, List<Part> parts) {
        var arch = (JoineryBlock) Oikos.JOINERY.get("oak_" + archStyle + "_arch");
        var sections = new HashMap<Integer,BlockState>();
        for (var state : arch.getStateDefinition().getPossibleStates())
            if (state.getValue(FACING) == archFront) sections.put(arch.index(state), state);
        var wall = new HashMap<BlockPos,BlockState>();
        var leaf = door.defaultBlockState().setValue(FACING,front).setValue(PanelDoorBlock.FITTED,
                archStyle.equals("georgian") ? PanelDoorBlock.Fit.GEORGIAN : PanelDoorBlock.Fit.STANDARD);
        for (int x = 0; x < width; x++) for (int y = 0; y < parts.size(); y++) {
            var at = base.relative(front.getCounterClockWise(),x).above(y);
            int index = table.section(width,parts.size(),archFront == front ? x : width-1-x,parts.size()-1-y);
            wall.put(at, leaf.setValue(PanellingBlock.PART,parts.get(y)));
            wall.put(at.relative(front.getOpposite()), sections.get(index));
        }
        return wall;
    }

    private static BlockGetter view(Map<BlockPos,BlockState> wall) {
        return (BlockGetter) Proxy.newProxyInstance(PanelDoorModelTest.class.getClassLoader(),
                new Class<?>[]{BlockGetter.class}, (proxy, method, args) -> {
                    assertEquals("getBlockState", method.getName());
                    return wall.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
                });
    }

    private static List<Vector3f> vertices(Mesh mesh) {
        var result = new ArrayList<Vector3f>();
        mesh.forEach(q -> {
            for (int i = 0; i < 4; i++) result.add(new Vector3f(q.x(i), q.y(i), q.z(i)));
        });
        return result;
    }

    @Test void flankingSconcesReachTheGeorgianCarvingButNotTheOtherRoom() throws IOException {
        var table = archTables().get("georgian_arch");
        withAtlas(sprites -> checkSconces(table, sprites));
    }

    private static void checkSconces(ArchTable table, TextureAtlasSprite[] sprites) {
        var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
        var door = Oikos.PANEL_DOORS.stream().filter(d -> d.path().equals("oak_georgian_panel_door"))
                .findFirst().orElseThrow();
        var fallback = bake(door.path(), Direction.NORTH, sprites[0]);
        var lamp = Oikos.LIGHTS.stream().filter(l -> l.fixture() == LightFixture.GEORGIAN_WALL)
                .findFirst().orElseThrow().defaultBlockState().setValue(PictureLightBlock.LIT, true);
        var panel = Oikos.PANELLING.stream().filter(p -> p.style().equals("georgian"))
                .findFirst().orElseThrow().defaultBlockState().setValue(PanellingBlock.LAYERS, 8);
        var parts = List.of(Part.DADO, Part.EXTRA, Part.MIDDLE, Part.CROWN);
        var base = new BlockPos(16, 66, 15);
        for (var front : Direction.Plane.HORIZONTAL) {
            var back = front.getOpposite();
            var across = front.getCounterClockWise();
            var wall = fittedWall(table, door, front, base, 3, "georgian", back, parts);
            wall.replaceAll((p,s) -> s.is(door) ? s.setValue(PanelDoorBlock.OFFSET,PanelDoorBlock.Mount.ARCH) : s);
            for (int i = 0; i < 3; i++) wall.remove(base.relative(across).relative(back).above(i));
            for (int side : new int[]{-1, 3}) {
                var mount = base.relative(across,side);
                for (int i = 0; i < 4; i++) wall.put(mount.relative(back).above(i),
                        PanellingBlock.withPart(panel.setValue(FACING,front),parts.get(i)));
                wall.put(mount.above(2), lamp.setValue(FACING,front));
            }
            for (int side : new int[]{-1, 3}) {
                var pos = base.relative(across,side).above(2);
                var light = PictureLighting.describe(view(wall), pos, wall.get(pos));
                // The whole closed door merges into one blocker. Decode it as in picture_light.glsl.
                var boxes = shadowBoxes(light);
                assertEquals(1, boxes.size());
                var blocker = boxes.get(0);
                var source = light.origin().add(0,light.optics().w,0);
                var at = pos.relative(across,side < 0 ? 1 : -1);
                var field = Vec3.atCenterOf(at).relative(back,.5);
                var model = model(models,sprites,wall.get(at),fallback);
                var relief = new DoubleSummaryStatistics();
                render(wall,at,model).forEach(q -> {
                    if (q.tag() != FurnitureMeshes.WOOD || q.lightFace() != front) return;
                    var wood = Vec3.atLowerCornerOf(at).add(q.x(0),q.y(0),q.z(0));
                    double projection = wood.subtract(field).dot(Vec3.atLowerCornerOf(front.getNormal()))*64;
                    if (projection <= 0 || wood.distanceTo(source) >= light.optics().y) return;
                    relief.accept(projection);
                    assertTrue(blocker.clip(source,wood).isEmpty(), "Shadow on the door at " + projection);
                });
                assertTrue(relief.getMin() < 1.2 && relief.getMax() > 3.9, "Sample the recessed field and stile");
                assertTrue(blocker.clip(source,field.add(0,1,0)).isEmpty(), "Shadow on the arch face");
                assertTrue(blocker.clip(source,field.relative(back,4/64.)).isPresent(), "Light through a closed leaf");
            }
        }
    }

    @Test void gothicSconcesOnThinPanelsLightTheRecessedDoorAndStopAtTimber() throws IOException {
        var table = archTables().get("gothic_arch");
        withAtlas(sprites -> checkGothicSconces(table, sprites));
    }

    private static void checkGothicSconces(ArchTable table, TextureAtlasSprite[] sprites) {
        var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
        var door = Oikos.PANEL_DOORS.stream().filter(d -> d.path().equals("oak_gothic_panel_door"))
                .findFirst().orElseThrow();
        var fallback = bake(door.path(), Direction.NORTH, sprites[0]);
        var lamp = Oikos.LIGHTS.stream().filter(l -> l.fixture() == LightFixture.GOTHIC_WALL)
                .findFirst().orElseThrow().defaultBlockState().setValue(PictureLightBlock.LIT,true)
                .setValue(PictureLightBlock.SIZE,PictureLightBlock.Size.SMALL);
        var panel = Oikos.PANELLING.stream().filter(p -> p.style().equals("gothic"))
                .findFirst().orElseThrow().defaultBlockState().setValue(PanellingBlock.LAYERS,1);
        var parts = List.of(Part.DADO, Part.EXTRA, Part.MIDDLE, Part.CROWN);
        var base = new BlockPos(16,66,15);
        for (var front : Direction.Plane.HORIZONTAL) {
            var across = front.getCounterClockWise();
            var back = front.getOpposite();
            var wall = fittedWall(table,door,front,base,3,"gothic",front,parts);
            for (int side : new int[]{-1,3}) {
                var mount = base.relative(across,side);
                for (int i = 0; i < 4; i++) wall.put(mount.above(i),
                        PanellingBlock.withPart(panel.setValue(FACING,front),parts.get(i)));
                wall.put(mount.relative(front).above(2),lamp.setValue(FACING,front));
            }
            for (boolean open : new boolean[]{false,true}) {
                wall.replaceAll((p,s) -> s.is(door) ? s.setValue(OPEN,open) : s);
                for (int side : new int[]{-1,3}) {
                    var mount = base.relative(across,side).above(2);
                    var pos = mount.relative(front);
                    var light = PictureLighting.describe(view(wall),pos,wall.get(pos));
                    var plane = Vec3.atCenterOf(mount).relative(back,.5);
                    var face = plane.relative(across,side < 0 ? 1 : -1);
                    // The wall plate is one eighth forward of the arch. The field
                    // is cut another 3.2/64 into the door behind the arch face.
                    var field = face.relative(back,3.2/64);
                    double limit = 2 * (light.data().m03() % 1);
                    assertTrue(light.bounds().contains(field), "Light grid ends before the carved field");
                    assertTrue(field.subtract(light.origin()).dot(Vec3.atLowerCornerOf(back.getNormal())) <= limit,
                            "Shader clips the door at the mounting panel");
                    assertTrue(field.distanceTo(light.origin()) < light.cone().y);
                    var boxes = shadowBoxes(light);
                    assertTrue(blocked(boxes,light.origin(),plane), "Light leaked through the mounting panel");
                    if (!open) {
                        assertFalse(blocked(boxes,light.origin(),field), "Shadow on recessed timber");
                        assertFalse(blocked(boxes,light.origin(),face.add(0,1,0)), "Shadow on Gothic arch");
                        var at = mount.relative(across,side < 0 ? 1 : -1);
                        var model = model(models,sprites,wall.get(at),fallback);
                        var relief = new DoubleSummaryStatistics();
                        render(wall,at,model).forEach(q -> {
                            if (q.tag() != FurnitureMeshes.WOOD || q.lightFace() != front) return;
                            var wood = Vec3.atLowerCornerOf(at).add(q.x(0),q.y(0),q.z(0));
                            // Allow a natural shadow at the edge of the projecting side panel.
                            if (wood.subtract(face).dot(Vec3.atLowerCornerOf(across.getNormal())) * (side < 0 ? 1 : -1) < 0) return;
                            relief.accept(wood.subtract(face).dot(Vec3.atLowerCornerOf(back.getNormal())) * 64);
                            assertTrue(light.bounds().contains(wood));
                            assertFalse(blocked(boxes,light.origin(),wood), "Shadow on the carved field");
                        });
                        assertTrue(relief.getMin() < .2 && relief.getMax() > 2.7, "Sample the stile and recessed field");
                    } else {
                        assertTrue(blocked(boxes,light.origin(),field), "The swung leaf casts a side shadow");
                    }
                    assertEquals(!open,blocked(boxes,face.relative(front,.2),face.relative(back,8/64.)),
                            "Only the closed leaf seals the passage");
                }
            }
        }
    }

    // Decode both the inline and overflow shadow boxes from the shader's actual light record.
    private static List<AABB> shadowBoxes(PictureLighting.Lamp light) {
        var boxes = new ArrayList<AABB>();
        for (int batch = 0; batch <= light.extra().length / 12; batch++) {
            for (int i = 0; i < 4; i++) {
                int at = (batch-1) * 12 + i;
                float x = batch == 0 ? light.data().get(1,i) : light.extra()[at];
                float y = batch == 0 ? light.data().get(2,i) : light.extra()[at+4];
                float z = batch == 0 ? light.data().get(3,i) : light.extra()[at+8];
                if (x == 0) break;
                var box = new AABB(PictureLightingTest.shadowMin(x), PictureLightingTest.shadowMin(y),
                        PictureLightingTest.shadowMin(z), PictureLightingTest.shadowMax(x),
                        PictureLightingTest.shadowMax(y), PictureLightingTest.shadowMax(z)).move(light.origin());
                boxes.add(box);
            }
        }
        return boxes;
    }

    private static boolean blocked(List<AABB> boxes, Vec3 start, Vec3 end) {
        return boxes.stream().anyMatch(b -> b.clip(start,end).isPresent());
    }

    @Test void fittedDoorsFollowTheArchOnBothFacesAcrossAllSixSpans() throws IOException {
        var tables = archTables();
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var base = new BlockPos(-16,64,15);
            for (var door : Oikos.PANEL_DOORS) {
                var table = tables.get(door.style()+"_arch");
                var fallback = bake(door.path(), Direction.NORTH, sprites[0]);
                int wood = 36 * Oikos.WOODS.indexOf(door.wood());
                int inlay = 36 * Oikos.WOODS.indexOf(Oikos.inlayWood(door.wood()));
                // Each style visits all six spans, divided between the three timbers.
                for (int width = 1 + wood/36; width <= 6; width += 3) {
                    var front = Direction.from2DDataValue(width % 4);
                    var wall = fittedWall(table,door,front,base,width);
                    var model = model(models,sprites,wall.get(base),fallback);
                    int[] faces = new int[5];
                    for (var entry : wall.entrySet()) {
                        if (!entry.getValue().is(door)) continue;
                        var at = entry.getKey();
                        var mesh = render(wall,at,model);
                        // In the widest Modern runs both upper corners are entirely masonry.
                        if (door.style().equals("modern") && width >= 5 && at.getY() == base.getY()+4
                                && (at.equals(base.above(4)) || at.equals(base.relative(front.getCounterClockWise(),width-1).above(4)))) {
                            assertTrue(vertices(mesh).isEmpty(), "Timber must not cover a solid arch corner");
                        }
                        mesh.forEach(q -> {
                            assertEquals(1, q.faceNormal().length(), Math.sqrt(3)/127);
                            var ac = new Vector3f(q.x(2)-q.x(0), q.y(2)-q.y(0), q.z(2)-q.z(0));
                            ac.cross(q.x(3)-q.x(1), q.y(3)-q.y(1), q.z(3)-q.z(1));
                            assertTrue(ac.isFinite() && ac.lengthSquared() > 0, "Degenerate clipped face");
                            int first = switch (q.tag()) {
                                case FurnitureMeshes.WOOD -> wood;
                                case FurnitureMeshes.INLAY -> inlay;
                                case FurnitureMeshes.BRASS -> BRASS;
                                default -> throw new AssertionError(q.tag());
                            };
                            int end = first == BRASS ? first+1 : first+36;
                            for (int i = 0; i < 4; i++) {
                                assertTrue(q.u(i)*SLOTS >= first-.001f && q.u(i)*SLOTS <= end+.001f);
                                assertTrue(q.v(i) >= -.00001f && q.v(i) <= 1.00001f);
                            }
                            if (q.lightFace() == front) faces[q.tag()] |= 1;
                            if (q.lightFace() == front.getOpposite()) faces[q.tag()] |= 2;
                        });
                    }
                    assertEquals(3, faces[FurnitureMeshes.WOOD]);
                    assertEquals(3, faces[FurnitureMeshes.BRASS]);
                    assertEquals(door.style().equals("modern") ? 0 : 3, faces[FurnitureMeshes.INLAY]);
                    // Compare the carving independently of the static casing at the same depth.
                    var world = view(wall);
                    var state = wall.get(base);
                    int mask = frameMask(state,world,base);
                    int rim = PanelDoorBlock.rim(world,base,state,mask);
                    int depth = PanelDoorBlock.depth(world,base,state);
                    var manual = state.setValue(PanelDoorBlock.FITTED,PanelDoorBlock.Fit.NONE).setValue(PanelDoorBlock.OFFSET,PanelDoorBlock.Mount.ARCH);
                    assertFalse(vertices(model.movingLeaf(world,state,base,mask,rim,depth)).equals(
                            vertices(model.movingLeaf(world,manual,base,mask,rim,depth))), "Fitted carving must change");
                    if (width > 2) {
                        wall.replaceAll((p,s) -> s.is(door) ? s.setValue(OPEN,true) : s);
                        var middle = base.relative(front.getCounterClockWise(),width/2).above(4);
                        assertTrue(vertices(render(wall,middle,model)).isEmpty(), "No square lintel across an open arch");
                    }
                }
            }
        });
    }

    // Read the two edges of the actual inlay where it leaves a rendered block.
    // Coordinates are 64ths from the top left of a south-facing door.
    private static DoubleSummaryStatistics bandAt(Mesh mesh, Direction side, Direction edge) {
        var band = new DoubleSummaryStatistics();
        mesh.forEach(q -> {
            if (q.tag() != FurnitureMeshes.INLAY || q.lightFace() != side) return;
            for (int i = 0; i < 4; i++) {
                double x = 64*q.x(i), drop = 64*(1-q.y(i));
                // Adjacent leaves each stop 0.015 units short of their shared edge.
                if ((edge == Direction.WEST && x < .03) || (edge == Direction.EAST && x > 63.97)) band.accept(drop);
                if ((edge == Direction.UP && drop < .001) || (edge == Direction.DOWN && drop > 63.999)) band.accept(x);
            }
        });
        assertTrue(band.getMax()-band.getMin() > 1, "Missing inlay on " + side + " at " + edge);
        return band;
    }

    private static void assertBandJoin(DoubleSummaryStatistics a, DoubleSummaryStatistics b, double centre) {
        assertEquals(centre,(a.getMin()+a.getMax())/2,1,"Inlay must follow the arch");
        assertEquals(a.getMin(),b.getMin(),.05,"Lower coordinate of the inlay");
        assertEquals(a.getMax(),b.getMax(),.05,"Upper coordinate of the inlay");
    }

    // Interpolate along the emitted edges so that the sample need not coincide with a vertex.
    private static double timberDrop(Mesh mesh, double x) {
        var drops = new DoubleSummaryStatistics();
        mesh.forEach(q -> {
            if (q.tag() != FurnitureMeshes.WOOD) return;
            for (int i = 0; i < 4; i++) {
                int j = (i+1)%4;
                double a = q.x(i)*64, b = q.x(j)*64;
                if (a == b || x < Math.min(a,b) || x > Math.max(a,b)) continue;
                drops.accept(64*(1-q.y(i)-(q.y(j)-q.y(i))*(x-a)/(b-a)));
            }
        });
        return drops.getMin();
    }

    @Test void gothicDoorFollowsTheArchAcrossBothShouldersAndBothColumnJoins() throws IOException {
        var tables = archTables();
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var door = Oikos.PANEL_DOORS.stream().filter(d -> d.path().equals("oak_gothic_panel_door"))
                    .findFirst().orElseThrow();
            var base = new BlockPos(15,66,15);
            var parts = List.of(Part.DADO,Part.EXTRA,Part.MIDDLE,Part.CROWN);
            var front = Direction.SOUTH;
            var fallback = bake(door.path(),front,sprites[0]);
            for (var style : List.of("gothic","modern")) for (var archFront : List.of(front,front.getOpposite())) {
                var wall = fittedWall(tables.get(style+"_arch"),door,front,base,3,style,archFront,parts);
                var model = model(models,sprites,wall.get(base),fallback);
                var top = new Mesh[3];
                for (int x = 0; x < 3; x++) top[x] = render(wall,base.east(x).above(3),model);
                // The 3-wide Gothic opening drops 8.82 units at the point. Its Modern
                // counterpart has a level centre 22 units down. Allow slight overlap.
                double centre = timberDrop(top[1],32);
                if (style.equals("modern")) {
                    assertEquals(21.56,centre,.5);
                    for (int x : new int[]{28,36}) assertEquals(centre,timberDrop(top[1],x),.05);
                    continue;
                }
                assertEquals(8.37,centre,.5);
                for (int x : new int[]{28,36}) assertEquals(centre+2.38,timberDrop(top[1],x),.2);
                for (int x : new int[]{0,2}) {
                    assertEquals(54.2,timberDrop(top[x],32),.5,"Fit the shoulder of the arch");
                    var lower = render(wall,base.east(x).above(2),model);
                    for (var side : List.of(front,front.getOpposite())) {
                        var shoulder = bandAt(top[x],side,Direction.DOWN);
                        assertBandJoin(shoulder,bandAt(lower,side,Direction.UP),x == 0 ? 30.5 : 33.5);
                        var join = bandAt(top[x],side,x == 0 ? Direction.EAST : Direction.WEST);
                        assertBandJoin(join,bandAt(top[1],side,x == 0 ? Direction.WEST : Direction.EAST),35.2);
                    }
                }
            }
        });
    }

    @Test void retractingCentreTucksThePointIntoTheHingedLeafWithoutSplittingTheCourses() throws IOException {
        var door = Oikos.PANEL_DOORS.stream().filter(d -> d.style().equals("gothic")).findFirst().orElseThrow();
        var base = new BlockPos(15,66,15);
        var wall = fittedWall(archTables().get("gothic_arch"),door,Direction.SOUTH,base,3);
        wall.remove(base.east().north().above(3)); // Only the hinge column has a curved second row.
        var world = view(wall);
        for (float progress : new float[]{0,.25f,.5f,.75f,1}) {
            float below = 2;
            for (int y = 2; y <= 4; y++) {
                var at = base.east().above(y);
                var state = wall.get(at);
                int mask = frameMask(state,world,at);
                int rows = PanelDoorModel.retractRows(world,at.west(),state,mask);
                assertEquals(y-2,rows);
                var stack = new PoseStack();
                PanelDoorModel.pose(stack,state,mask,progress,1,10,68,rows);
                var matrix = stack.last().pose();
                assertEquals(below,y+matrix.transformPosition(new Vector3f(0,0,0)).y,.0001f);
                below = y+matrix.transformPosition(new Vector3f(0,1,0)).y;
            }
            if (progress >= .5f) assertTrue(below < 4.5f, "Centre point must clear the shoulder");
        }
    }

    @Test void shortWideDoorsKeepTheInlayAndGripsBelowTheDeepCentreStone() throws IOException {
        var tables = archTables();
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var door = Oikos.PANEL_DOORS.stream().filter(d -> d.style().equals("gothic")).findFirst().orElseThrow();
            var base = new BlockPos(15,66,15);
            for (String arch : List.of("gothic","modern")) {
                var wall = fittedWall(tables.get(arch+"_arch"),door,Direction.SOUTH,base,3,arch,
                        Direction.SOUTH,List.of(Part.SINGLE));
                var model = model(models,sprites,wall.get(base),bake(door.path(),Direction.SOUTH,sprites[0]));
                var inlay = new DoubleSummaryStatistics();
                var grip = new DoubleSummaryStatistics();
                for (int x = 0; x < 3; x++) {
                    var mesh = render(wall,base.east(x),model);
                    mesh.forEach(q -> {
                        for (int i = 0; i < 4; i++) {
                            if (q.tag() == FurnitureMeshes.INLAY) inlay.accept(q.y(i)*64);
                            if (q.tag() == FurnitureMeshes.BRASS) grip.accept(q.y(i)*64);
                        }
                    });
                }
                assertTrue(inlay.getCount() > 0 && grip.getCount() > 0);
                assertTrue(inlay.getMax() < (arch.equals("gothic") ? 39 : 32));
                assertTrue(grip.getMin() > 0 && grip.getMax() < inlay.getMax());
            }
        });
    }

    @Test void gothicOakDoorInAHollowGeorgianArchMatchesTheCompleteFrame() throws IOException {
        var table = archTables().get("georgian_arch");
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var door = Oikos.PANEL_DOORS.stream().filter(d -> d.path().equals("oak_gothic_panel_door"))
                    .findFirst().orElseThrow();
            var frame = (JoineryBlock) Oikos.JOINERY.get("oak_georgian_arch");
            var front = Direction.SOUTH;
            var base = new BlockPos(15,66,15);
            var parts = List.of(Part.DADO,Part.EXTRA,Part.MIDDLE,Part.CROWN);
            var doorState = door.defaultBlockState().setValue(FACING,front).setValue(PanelDoorBlock.OFFSET,PanelDoorBlock.Mount.ARCH)
                    .setValue(PanelDoorBlock.FITTED,PanelDoorBlock.Fit.GEORGIAN);
            var wall = new HashMap<BlockPos,BlockState>();
            for (int x = 0; x < 3; x++) for (int y = 0; y < 4; y++) {
                var at = base.east(x).above(y);
                wall.put(at,doorState.setValue(PanellingBlock.PART,parts.get(y)));
                int index = table.section(3,4,x,3-y);
                wall.put(at.north(),frame.getStateDefinition().getPossibleStates().stream()
                        .filter(s -> s.getValue(FACING) == front && frame.index(s) == index).findFirst().orElseThrow());
            }
            var hollow = new HashMap<>(wall);
            for (int y = 0; y < 3; y++) hollow.remove(base.east().north().above(y));
            var model = model(models,sprites,doorState,bake(door.path(),front,sprites[0]));
            for (int y = 0; y < 4; y++) {
                var at = base.east().above(y);
                var expected = vertices(render(wall,at,model));
                assertFalse(expected.isEmpty());
                assertEquals(expected,vertices(render(hollow,at,model)), "Centre course " + y);
                assertEquals(64, PanelDoorBlock.depth(null,null,hollow.get(at)));
            }
            hollow.replaceAll((p,s) -> s.is(door) ? s.setValue(OPEN,true) : s);
            for (int y = 0; y < 4; y++)
                assertTrue(vertices(render(hollow,base.east().above(y),model)).isEmpty());
        });
    }

    @Test void movingFittedCrownMeetsBothRestingPosesWithoutMovingTheStops() throws IOException {
        var table = archTables().get("gothic_arch");
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var door = Oikos.PANEL_DOORS.stream().filter(d -> d.style().equals("gothic")).findFirst().orElseThrow();
            var base = new BlockPos(15,64,-16);
            var front = Direction.WEST;
            var wall = fittedWall(table,door,front,base,2);
            var world = view(wall);
            var model = model(models,sprites,wall.get(base),bake(door.path(),front,sprites[0]));
            var open = new HashMap<>(wall);
            open.replaceAll((p,s) -> s.is(door) ? s.setValue(OPEN,true) : s);
            for (var at : List.of(base.above(4),base.above(4).relative(front.getCounterClockWise()))) {
                var state = wall.get(at);
                int mask = frameMask(state,world,at);
                int rim = PanelDoorBlock.rim(world,at,state,mask);
                int depth = PanelDoorBlock.depth(world,at,state);
                var leaf = vertices(model.movingLeaf(world,state,at,mask,rim,depth));
                var shut = vertices(render(wall,at,model));
                var swung = vertices(render(open,at,model));
                assertFalse(leaf.isEmpty());
                assertEquals(shut.size(),swung.size());
                int fixed = shut.size()-leaf.size();
                assertTrue(fixed >= 0);
                assertEquals(shut.subList(0,fixed),swung.subList(0,fixed));
                assertEquals(shut.subList(fixed,shut.size()),leaf);
                var stack = new PoseStack();
                PanelDoorModel.pose(stack,state,mask,1,0,rim,depth,0);
                for (int i = 0; i < leaf.size(); i++) {
                    var end = stack.last().pose().transformPosition(leaf.get(i));
                    assertTrue(end.distance(swung.get(fixed+i)) < .0001f, "Crown jumps at the end of the swing");
                }
            }
        });
    }

    @Test void allTimbersThreeStylesAndAllOffsetsKeepTheSameCarvingThroughoutTheSwing() {
        withAtlas(sprites -> {
            var models = new OikosClient.Models(IndigoRenderer.INSTANCE);
            var origin = new BlockPos(-16,64,15);
            for (var door : Oikos.PANEL_DOORS) {
                var fallback = bake(door.path(), Direction.NORTH, sprites[0]);
                for (var face : Direction.Plane.HORIZONTAL) for (var offset : PanelDoorBlock.Mount.values()) {
                    var state = door.defaultBlockState().setValue(FACING,face).setValue(PanelDoorBlock.OFFSET,offset)
                            .setValue(PanellingBlock.PART,PanellingBlock.Part.BOTTOM);
                    var model = model(models,sprites,state,fallback);
                    assertTrue(SodiumTerrain.furniture(model));
                    for (int sides : new int[]{LEFT, RIGHT, LEFT | RIGHT}) {
                        int mask = sides | BOTTOM;
                        var open = state.setValue(OPEN,true);
                        var wall = new HashMap<>(Map.of(origin,open,origin.above(),open));
                        if ((sides & LEFT) == 0) wall.put(origin.relative(face.getClockWise()),open);
                        if ((sides & RIGHT) == 0) wall.put(origin.relative(face.getCounterClockWise()),open);
                        int rim = PanelDoorBlock.RIM;
                        if (offset.recessed() && sides != (LEFT | RIGHT)) {
                            var frame = Oikos.JOINERY.get("oak_georgian_arch");
                            var jamb = frame.getStateDefinition().getPossibleStates().stream()
                                    .filter(s -> s.getValue(FACING) == face && ((com.oliver.oikos.JoineryBlock) frame).index(s) == 5)
                                    .findFirst().orElseThrow();
                            wall.put(origin.relative(face.getOpposite()), jamb);
                            rim = 11;
                        }
                        int depth64 = offset == PanelDoorBlock.Mount.ARCH && sides != (LEFT | RIGHT) ? 64 : offset.depth;
                        var animated = model.movingLeaf(null,state,origin,mask,rim,depth64);
                        var matrix = new PoseStack();
                        PanelDoorModel.pose(matrix,state,mask,1,0,rim,depth64,0);
                        var points = new ArrayList<Vector3f>();
                        boolean[] material = new boolean[5];
                        int[] bevels = {0};
                        animated.forEach(q -> {
                            material[q.tag()] = true;
                            if (q.tag() == FurnitureMeshes.BRASS) {
                                var normal = q.faceNormal();
                                assertTrue(normal.isFinite());
                                if (Math.max(Math.abs(normal.x()),Math.max(Math.abs(normal.y()),Math.abs(normal.z()))) < .99)
                                    bevels[0]++;
                            }
                            for (int i=0;i<4;i++) {
                                float depth = .5f - face.getStepX()*(q.x(i)-.5f) - face.getStepZ()*(q.z(i)-.5f);
                                if (q.tag() < 2) assertEquals(depth64/64f,depth,4.01/64f);
                                points.add(matrix.last().pose().transformPosition(q.x(i),q.y(i),q.z(i),new Vector3f()));
                            }
                        });
                        assertTrue(bevels[0] > 32, "Keep angled fittings on both faces");
                        assertTrue(material[FurnitureMeshes.BRASS] && material[FurnitureMeshes.WOOD]);
                        var terrain = render(wall,origin,model);
                        int[] count = {0};
                        terrain.forEach(q -> {
                            assertTrue(q.faceNormal().isFinite());
                            for (int i=0;i<4;i++) count[0]++;
                        });
                        int[] cursor = {points.size()-count[0]};
                        assertTrue(cursor[0] < 0);
                        terrain.forEach(q -> {
                            for (int i=0;i<4;i++) {
                                int n = cursor[0]++;
                                if (n < 0) continue; // Fixed jambs stay in the terrain.
                                assertTrue(points.get(n).distance(q.x(i),q.y(i),q.z(i)) < .0001f,
                                        () -> state + " with sides " + sides + " at " + n);
                            }
                        });
                    }
                }
            }
        });
    }
}

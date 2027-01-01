package com.oliver.oikos.client;

import com.oliver.oikos.ShallowStairsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;

import java.util.ArrayList;
import java.util.List;

import static net.minecraft.core.Direction.*;

/** Exterior only. Like ERYDON, split the lower stair at the grain boundary below its owner. */
final class PolishedGeometry {
    record Point(float x, float y, float z) {
        Point transform(int turns, boolean mirror) {
            float h = mirror ? 1 - y : y;
            return switch (turns) {
                case 1 -> new Point(1-z, h, x);
                case 2 -> new Point(1-x, h, 1-z);
                case 3 -> new Point(z, h, 1-x);
                default -> mirror ? new Point(x, h, z) : this;
            };
        }

        boolean boundary(Direction side) {
            return switch (side) {
                case UP -> y == 1;
                case DOWN -> y == 0;
                case NORTH -> z == 0;
                case SOUTH -> z == 1;
                case WEST -> x == 0;
                case EAST -> x == 1;
            };
        }
    }

    record Face(Direction side, Point a, Point b, Point c, Point d) {
        boolean below() {
            return a.y < 0 || b.y < 0 || c.y < 0 || d.y < 0;
        }

        Direction cull() {
            // The lip has a different neighbour from its owning cell.
            return !below() && a.boundary(side) && b.boundary(side) && c.boundary(side) && d.boundary(side)
                    ? side : null;
        }

        Face transform(int turns, boolean mirror) {
            Direction face = side;
            if (face.getAxis().isHorizontal()) {
                for (int i = 0; i < turns; i++) face = face.getClockWise();
            } else if (mirror) face = face.getOpposite();
            return new Face(face, a.transform(turns, mirror), (mirror ? d : b).transform(turns, mirror),
                    c.transform(turns, mirror), (mirror ? b : d).transform(turns, mirror));
        }
    }

    private final List<Face> faces = new ArrayList<>(12);

    static List<Face> of(BlockState state) {
        var geometry = new PolishedGeometry();
        if (state.getBlock() instanceof StairBlock) {
            geometry.stairs(state);
        } else {
            geometry.cuboid(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).bounds());
        }
        return List.copyOf(geometry.faces);
    }

    private void cuboid(AABB box) {
        float x = (float) box.minX, y = (float) box.minY, z = (float) box.minZ;
        float x1 = (float) box.maxX, y1 = (float) box.maxY, z1 = (float) box.maxZ;
        tread(x, z, x1, z1, y1);
        faces.add(new Face(DOWN, new Point(x,y,z), new Point(x1,y,z), new Point(x1,y,z1), new Point(x,y,z1)));
        wall(NORTH, x1,z, x,z, y,y,y1);
        wall(SOUTH, x,z1, x1,z1, y,y,y1);
        wall(WEST, x,z, x,z1, y,y,y1);
        wall(EAST, x1,z1, x1,z, y,y,y1);
    }

    private void stairs(BlockState state) {
        StairsShape shape = state.getValue(StairBlock.SHAPE);
        boolean inner = shape == StairsShape.INNER_LEFT || shape == StairsShape.INNER_RIGHT;
        boolean outer = shape == StairsShape.OUTER_LEFT || shape == StairsShape.OUTER_RIGHT;
        boolean shallow = state.getBlock() instanceof ShallowStairsBlock;
        boolean upper = shallow && ((ShallowStairsBlock) state.getBlock()).upper();
        float low = shallow ? upper ? .75f : .25f : .5f;
        float high = shallow && !upper ? .5f : 1;
        float foot = shallow && !upper ? -.5f : 0, heel = upper ? .5f : 0;

        // North-facing straight and left turns. Right turns share the same
        // surfaces rotated an extra quarter turn, including the mitred pitch.
        tread(0,0, outer ? .5f : 1,.5f, high);
        tread(inner ? .5f : 0,.5f, 1,1, low);
        if (inner) tread(0,.5f, .5f,1, high);
        if (outer) tread(.5f,0, 1,.5f, low);
        wall(SOUTH, inner ? .5f : 0,.5f, outer ? .5f : 1,.5f, low,low,high);
        if (inner || outer) wall(EAST, .5f,inner ? 1 : .5f, .5f,inner ? .5f : 0, low,low,high);

        Point nw = new Point(0,heel,0), ne = new Point(1,outer ? foot : heel,0);
        Point se = new Point(1,foot,1), sw = new Point(0,inner ? heel : foot,1);
        if (shallow && (inner || outer)) {
            // Pad triangles A-B-C-A so the first tangent basis is always defined.
            faces.add(new Face(DOWN, nw,ne,se,nw));
            faces.add(new Face(DOWN, nw,se,sw,nw));
        } else {
            faces.add(new Face(DOWN, nw,ne,se,sw));
        }
        edge(NORTH, ne,nw, outer ? low : high, high);
        edge(SOUTH, se,sw, low, inner ? high : low);
        edge(WEST, sw,nw, inner ? high : low, high);
        edge(EAST, se,ne, low, outer ? low : high);

        int turns = (state.getValue(StairBlock.FACING).get2DDataValue() + 2) & 3;
        if (shape == StairsShape.INNER_RIGHT || shape == StairsShape.OUTER_RIGHT) turns = (turns + 1) & 3;
        boolean mirror = !shallow && state.getValue(StairBlock.HALF) == Half.TOP;
        if (turns != 0 || mirror) {
            int rotation = turns;
            faces.replaceAll(face -> face.transform(rotation, mirror));
        }
    }

    // Each exposed side runs uphill or stays level. Do not cull surfaces
    // extending below the owner's cell or stretch the grain over that seam.
    private void edge(Direction side, Point a, Point b, float low, float high) {
        if (a.y < 0) wall(side, a.x,a.z, b.x,b.z, a.y,b.y,0);
        float start = Math.max(0,a.y), end = Math.max(0,b.y);
        if (low == high) {
            wall(side, a.x,a.z, b.x,b.z, start,end,high);
        } else {
            float x = (a.x+b.x)/2, z = (a.z+b.z)/2, y = (start+end)/2;
            wall(side, a.x,a.z, x,z, start,y,low);
            wall(side, x,z, b.x,b.z, y,end,high);
        }
    }

    private void tread(float x, float z, float x1, float z1, float y) {
        faces.add(new Face(UP, new Point(x,y,z), new Point(x,y,z1), new Point(x1,y,z1), new Point(x1,y,z)));
    }

    private void wall(Direction side, float x, float z, float x1, float z1, float y, float y1, float top) {
        Point a = new Point(x,y,z), b = new Point(x1,y1,z1), c = new Point(x1,top,z1), d = new Point(x,top,z);
        boolean reverse = (x1-x)*side.getStepZ() - (z1-z)*side.getStepX() < 0;
        if (y1 == top) faces.add(reverse ? new Face(side,a,d,b,a) : new Face(side,a,b,d,a));
        else faces.add(reverse ? new Face(side,a,d,c,b) : new Face(side,a,b,c,d));
    }
}

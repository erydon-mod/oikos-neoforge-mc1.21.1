package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.StringRepresentable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static com.oliver.oikos.BookshelfDoorBlock.BOTTOM;
import static com.oliver.oikos.BookshelfDoorBlock.TOP;
import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;

/** A cell of one complete opening. Both the stone and timber arrangements
 * resolve locally, including the small return of the rail below the head. */
public record ArchCrown(String style, int width, int rows, int column, int row) {

    /** Viewed from the arch's facing side, measured from the top left. */
    private record Cell(int width, int height, int column, int row) {}

    private static final List<Map<String, Cell>> STANDARD = layouts(false);
    private static final List<Map<String, Cell>> GEORGIAN = layouts(true);
    private static final Map<String, Cell[]> TIMBER = Map.of(
            "gothic", timber("gothic"), "modern", timber("modern"), "georgian", timber("georgian"));

    private static int headRows(String style, int width) {
        if (style.equals("georgian")) return (width + 2) / 3;
        return width < 3 ? 1 : (2 * width + 2) / 3;
    }

    private static Cell[] timber(String style) {
        var layout = JoineryLayout.forDesign(style, "arch");
        var cells = new Cell[layout.size()];
        for (int width = 1; width <= 6; width++) {
            for (int h = 1; h <= headRows(style, width); h++) {
                for (int x = 0; x < width; x++) for (int row = 0; row < h; row++) {
                    int index = layout.select(width, h, x, row, true);
                    if (layout.meshes(index).length > 0) cells[index] = new Cell(width, h, x, row);
                }
            }
        }
        return cells;
    }

    public static ArchCrown at(BlockGetter world, BlockPos backing, Direction front, int mask) {
        var cell = locate(JoineryBlock.read(world, backing), front, mask, 0);
        if (cell != null || (mask & TOP) != 0) return cell;
        return locate(JoineryBlock.read(world, backing.above()), front, mask, 1);
    }

    private static ArchCrown locate(BlockState state, Direction front, int mask, int below) {
        String style = ArchDoorFit.style(state);
        if (style == null || state.getValue(FACING).getAxis() != front.getAxis()) return null;
        Cell cell;
        if (state.getBlock() instanceof JoineryBlock frame) {
            int index = frame.index(state);
            cell = index < 0 ? null : TIMBER.get(style)[index];
        } else cell = stone(state, style);
        if (cell == null) return null;
        int column = state.getValue(FACING) == front ? cell.column : cell.width-1-cell.column;
        // The centre of a three-wide head uses the same block for both heights.
        int rows = (mask & (TOP | BOTTOM)) == (TOP | BOTTOM) ? 1 :
                Math.min(cell.height, headRows(style, cell.width));
        return new ArchCrown(style, cell.width, rows, column, cell.row + below);
    }

    // Decode ERYDON's saved arrangement without linking its block classes.
    private static Cell stone(BlockState state, String style) {
        int width = ArchDoorFit.stoneWidth(state);
        if (width < 1 || width > 6) return null;
        var arr = state.getBlock().getStateDefinition().getProperty("arr");
        if (arr == null || !(state.getValue(arr) instanceof StringRepresentable value)) return null;
        return switch (style) {
            case "georgian" -> GEORGIAN.get(width - 1).get(value.getSerializedName());
            case "gothic", "modern", "romanesque" -> STANDARD.get(width - 1).get(value.getSerializedName());
            default -> null;
        };
    }

    // Index the finite set of head names once. Jambs and voids have no entry.
    private static List<Map<String, Cell>> layouts(boolean georgian) {
        return IntStream.rangeClosed(1, 6).mapToObj(width -> {
            var cells = new HashMap<String, Cell>();
            for (int x = 0; x < width; x++) {
                // Georgian counts counterclockwise like Oikos. All other stone
                // arches count clockwise from the opposite end of the span.
                int column = georgian ? x : width - 1 - x;
                String side = x == 0 ? "l" : "r";
                if (width == 1) {
                    cells.put("small_top", new Cell(1, 6, 0, 0));
                } else if (width == 2) {
                    cells.put("double_top_" + side, new Cell(2, 6, column, 0));
                } else if (width == 3) {
                    // Both full and single-course heads share the centre stone.
                    cells.put(x == 1 ? "top_large" : "triple_top_" + side, new Cell(3, 6, column, 0));
                    if (x != 1 && !georgian) {
                        cells.put("triple_single_" + side, new Cell(3, 1, column, 0));
                        cells.put("triple_row2_" + side, new Cell(3, 6, column, 1));
                    }
                } else {
                    int edge = Math.min(x, width - 1 - x);
                    String role = x * 2 == width - 1 ? "c" : (x < width / 2 ? "l" : "r") + edge;
                    int maxRows = georgian ? 2 : (2 * width + 2) / 3;
                    for (int rows = 1; rows <= maxRows; rows++) {
                        // Georgian has only short and full heads. The others
                        // stretch their three-wide template to the saved rows.
                        int height = georgian && rows > 1 ? 6 : rows;
                        for (int row = 0; row < rows; row++) {
                            cells.put("wide_h" + rows + "_y" + row + "_" + role,
                                    new Cell(width, height, column, row));
                        }
                    }
                }
            }
            if (!georgian && width > 1) {
                Map.copyOf(cells).forEach((name, cell) -> cells.put(name + "_column", cell));
            }
            return Map.copyOf(cells);
        }).toList();
    }
}

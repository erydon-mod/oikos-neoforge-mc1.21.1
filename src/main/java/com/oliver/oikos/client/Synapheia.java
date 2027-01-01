package com.oliver.oikos.client;

import com.oliver.oikos.BathroomBlock;
import com.oliver.oikos.PanellingBlock;
import com.oliver.oikos.SilkColour;
import com.oliver.oikos.SofaBlock;
import com.oliver.oikos.TableBlock;
import com.oliver.oikos.WineRackBlock;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;

import java.util.ArrayList;
import java.util.function.Function;

/**
 * Oikos subset of ERYDON Synapheia. Both the connected overlay and the
 * repeating substrate use the final world-facing texture cell.
 * Panel carving stays within the same grain tile at all eight depths.
 */
final class Synapheia {
    static final int TILES = 36;
    static final int LAYOUTS = 12;
    private static final int POOL_SIZE = LAYOUTS / 2;
    private static final BookPair[][] PAIRS = pairs();

    private Synapheia() {}

    // Resolve all dye/trim bounds from this atlas, including after a pack reload.
    static TextureAtlasSprite[][] silks(Function<String, TextureAtlasSprite> textures) {
        TextureAtlasSprite[][] result = new TextureAtlasSprite[SilkColour.values().length][2];
        for (SilkColour colour : SilkColour.values()) {
            for (int i = 0; i < 2; i++) {
                var sprite = textures.apply(colour.path(i == 1));
                result[colour.ordinal()][i] = sprite;
                ShotSilk.register(colour, i == 1, sprite);
            }
        }
        return result;
    }

    static Mesh[] sofaParts(FurnitureMeshes bank, String style, Direction front, boolean item) {
        int dir = front.get2DDataValue();
        if (item) return new Mesh[]{bank.group(style + "/icon")[dir]};
        var roles = SofaBlock.Section.values();
        Mesh[] parts = new Mesh[roles.length];
        for (var role : roles) parts[role.ordinal()] = bank.group(style + "/" + role.mesh)[dir];
        return parts;
    }

    // Select the left end, right end or centre section independently of
    // the finish. A valve change adds the water without rebaking the shell.
    static Mesh[][] bathroomParts(FurnitureMeshes library, BathroomBlock block, Direction front, String variant) {
        String key = block.path() + "/";
        int rotation = front.get2DDataValue();
        if (variant.equals("inventory")) return new Mesh[][]{{library.group(key + "icon")[rotation]}};
        boolean sink = block.fixture() == BathroomBlock.Fixture.SINK;
        boolean large = sink && variant.contains("large=true");
        if (large) key = block.path().substring(0, block.path().length() - "sink".length()) + "large_sink/";
        String part = variant.contains("middle=true") ? "3" : variant.contains("secondary=true") ? "2" : "";
        if (variant.contains("pedestal=false")) key += "counter/";
        // "extension=true" also ends with "on=true". Match the entire property.
        boolean wet = ("," + variant + ",").contains(",on=true,");
        int count = switch (block.fixture()) {
            case SHOWER -> 16;
            case BATH -> 4;
            default -> 1;
        };
        Mesh[][] layouts = new Mesh[count][];
        for (int mask = 0; mask < count; mask++) {
            String prefix = mask == 0 ? key : key + "join" + mask + "/";
            Mesh shell = library.group(prefix + "base" + part)[rotation];
            if (wet || block.fixture() == BathroomBlock.Fixture.TOILET) {
                Mesh overlay = library.group(prefix + (wet ? "on" : "off") + part)[rotation];
                layouts[mask] = new Mesh[]{shell, overlay};
            } else layouts[mask] = new Mesh[]{shell};
        }
        return layouts;
    }

    // Select references to shared, pre-rotated parts. The east end of a
    // north rail is its clockwise neighbour. The leg belongs to that end.
    static Mesh[] tableParts(FurnitureMeshes library, String prefix, String style, int mask) {
        String path = prefix + style + "/";
        var parts = new ArrayList<Mesh>();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (!TableBlock.exposed(mask, side)) continue;
            int rotation = side.get2DDataValue();
            boolean east = TableBlock.exposed(mask, side.getClockWise());
            boolean west = TableBlock.exposed(mask, side.getCounterClockWise());
            int ends = (east ? 1 : 0) | (west ? 2 : 0);
            parts.add(library.group(path + "rail" + ends)[rotation]);
            if (style.equals("georgian")) parts.add(library.group(path + "ornament")[rotation]);
            if (east) parts.add(library.group(path + "leg")[rotation]);
        }
        return parts.toArray(Mesh[]::new);
    }

    // Mirror bits are left, right, below and above as seen from the room.
    // Check the mounting surface too so a change of panelling depth ends a frame.
    static int mirrorMask(BlockAndTintGetter world, BlockPos pos, BlockState state, Direction front, int inset) {
        return mirrorEdge(world, pos.relative(front.getClockWise()), state, front, inset, 1)
                | mirrorEdge(world, pos.relative(front.getCounterClockWise()), state, front, inset, 2)
                | mirrorEdge(world, pos.below(), state, front, inset, 4)
                | mirrorEdge(world, pos.above(), state, front, inset, 8);
    }

    private static int mirrorEdge(BlockAndTintGetter world, BlockPos neighbor, BlockState state,
                                  Direction front, int inset, int bit) {
        return world.getBlockState(neighbor) == state && PanellingBlock.insetEighths(world, neighbor, front) == inset
                ? bit : 0;
    }

    // Only query a diagonal if both of its rails continue. Order is
    // lower left, lower right, upper left, upper right, seen from the front.
    static boolean mirrorReturn(BlockAndTintGetter world, BlockPos pos, BlockState state, Direction front,
                                int inset, int mask, int corner) {
        int rails = (1 << (corner & 1)) | (4 << (corner >> 1));
        if ((mask & rails) != rails) return false;
        var side = (corner & 1) == 0 ? front.getClockWise() : front.getCounterClockWise();
        var diagonal = pos.relative(side).above(corner < 2 ? -1 : 1);
        return mirrorEdge(world, diagonal, state, front, inset, 1) == 0;
    }

    static final int WINE_LAYOUTS = 6;

    // Glazing moves independently of the structure. A state change must not
    // break a join even while part of the group is waiting for its packet.
    static int wineMask(BlockAndTintGetter world, BlockPos pos, BlockState state, Direction front) {
        if (world == null || pos == null || state == null) return 0;
        Direction left = front.getClockWise();
        return (WineRackBlock.matches(state, world.getBlockState(pos.relative(left))) ? 1 : 0)
                | (WineRackBlock.matches(state, world.getBlockState(pos.relative(left.getOpposite()))) ? 2 : 0)
                | (WineRackBlock.matches(state, world.getBlockState(pos.below())) ? 4 : 0)
                | (WineRackBlock.matches(state, world.getBlockState(pos.above())) ? 8 : 0);
    }

    // One extra lookup for a supported rack. No downward walk or saved row number.
    static int wineTier(BlockAndTintGetter world, BlockPos pos, BlockState state, int mask) {
        if ((mask & 4) == 0) return 0;
        return WineRackBlock.matches(state, world.getBlockState(pos.below(2))) ? 2 : 1;
    }

    // Split the six arrangements into two pools, as for the library. Random
    // within each pool, stable on reload and different from every direct neighbour.
    static int wineLayout(BlockPos pos) {
        if (pos == null) return 0;
        int layout = books(pos.getX(), pos.getY(), pos.getZ()).front();
        int choices = WINE_LAYOUTS / 2;
        return (layout / POOL_SIZE) * choices + layout % choices;
    }

    // Stepped runs need their exposed moulding ends. The optional inlay is
    // local to the arch and never interrupts the joint between matching bays.
    static boolean joinsPanel(BlockAndTintGetter world, BlockPos neighbour, BlockState panel,
                              Direction covered, PanellingBlock.Part part) {
        var other = world.getBlockState(neighbour);
        return PanellingBlock.matchesFace(panel, other, covered)
                && PanellingBlock.profile(world, neighbour, other, covered) == part;
    }

    // Inverse of Erydon Synapheia's connectedTileIndex, W, SW, S, SE, E, NE, N, NW.
    private static final int[] MASKS = {
                0, 16, 17, 1, 20, 5, 84, 21, 117, 93, 215, 245,
                4, 28, 31, 7, 80, 65, 81, 69, 213, 87, 95, 125,
                68, 124, 255, 199, 92, 23, 116, 29, 247, 253, 119, 221,
                64, 112, 241, 193, 113, 197, 209, 71, 223, 127, 85
        };
    private static final int[] CONNECTED = indices();

    static int connectedMask(int tile) {
        return MASKS[tile];
    }

    private static int[] indices() {
        var index = new int[256];
        for (int i = 0; i < MASKS.length; i++) index[MASKS[i]] = i;
        return index;
    }

    static int connectedTileIndex(int neighbours) {
        // A diagonal contributes only between two connected edges.
        int edges = neighbours & 0x55;
        int eligible = (edges << 1) & ((edges >>> 1) | (edges << 7));
        return CONNECTED[edges | (neighbours & eligible)];
    }

    // SynapheiaRepeatSelection.GRID -> ErydonCtmService.repeatTileIndex.
    static int repeatTileIndex(int x, int y, int z, Direction face) {
        int tileX = switch (face) {
            case NORTH -> -x - 1;
            case WEST -> z;
            case EAST -> -z - 1;
            default -> x;
        };
        int tileY = switch (face) {
            case DOWN -> -z - 1;
            case UP -> z;
            default -> -y;
        };
        return Math.floorMod(tileY, 6) * 6 + Math.floorMod(tileX, 6);
    }

    // SynapheiaCellGeometry and SpiralStairCtmGeometry, after the model's Y rotation.
    static float u(Direction face, float x, float z) {
        float s = clamp(switch (face) {
            case EAST, WEST -> z;
            default -> x;
        });
        return face == Direction.NORTH || face == Direction.EAST ? 1 - s : s;
    }

    static float v(Direction face, float y, float z) {
        float t = clamp(face.getAxis() == Direction.Axis.Y ? z : y);
        return face == Direction.UP ? t : 1 - t;
    }

    private static float clamp(float coordinate) {
        return Math.max(0, Math.min(1, coordinate));
    }

    // SynapheiaRepeatSelection.STAGGERED_RANDOM, adapted to two groups of six.
    // Both sides use the same pool, so even reversed neighbours cannot repeat.
    static BookPair books(int x, int y, int z) {
        int pool = (x ^ y ^ z) & 1;
        int hash = x * 0x8da6b343 ^ y * 0xd8163841 ^ z * 0xcb1ab31f;
        hash = (hash ^ (hash >>> 16)) * 0x7feb352d;
        hash = (hash ^ (hash >>> 15)) * 0x846ca68b;
        hash ^= hash >>> 16;
        return PAIRS[pool][Integer.remainderUnsigned(hash, PAIRS[pool].length)];
    }

    // Shift within the same staggered pool using the six-cell grid. Moving two
    // or four cells along any axis changes this phase, so a whole bay cannot
    // repeat within six blocks even if the hash picks the same top row again.
    static int rowPhase(int x, int y, int z) {
        return Math.floorMod(x + 2 * y + z, POOL_SIZE);
    }

    static int lowerRow(int upper, int phase) {
        int shifted = upper + phase;
        return shifted % POOL_SIZE + (upper < POOL_SIZE ? 0 : POOL_SIZE);
    }

    record BookPair(int front, int back) {
        int outward(Direction face) {
            return switch (face) {
                case NORTH, WEST -> front;
                case SOUTH, EAST -> back;
                default -> throw new IllegalArgumentException("Book spines face horizontally");
            };
        }
    }

    // The lesser X/Z block owns a seam. The two halves use the world face rather than
    // the facing of either block, so turning one block cannot mismatch the bindings.
    static BookPair joint(int x, int y, int z) {
        return books(x, y ^ 0x7813, z);
    }

    private static BookPair[][] pairs() {
        BookPair[][] pairs = new BookPair[2][POOL_SIZE * (POOL_SIZE - 1)];
        for (int pool = 0; pool < pairs.length; pool++) {
            int base = pool * POOL_SIZE;
            for (int i = 0; i < pairs[pool].length; i++) {
                int front = i % POOL_SIZE;
                int back = (front + 1 + i / POOL_SIZE) % POOL_SIZE;
                pairs[pool][i] = new BookPair(base + front, base + back);
            }
        }
        return pairs;
    }
}

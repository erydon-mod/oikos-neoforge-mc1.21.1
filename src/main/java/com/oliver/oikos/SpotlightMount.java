package com.oliver.oikos;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;

/** The spotlight owns the air cell below the ceiling. Rise is measured from its top face. */
public final class SpotlightMount {
    private SpotlightMount() {}

    // Dimensions from ERYDON's authored models in sixteenths. A cover's
    // selectable skin is 0.01 thick, but the visible surface ends at 0.06.
    private static final double COVER = (16 - .06) / 16;
    private static final double DECK = 15.5 / 16;
    private static final double PETALS = 14.57972 / 16;

    /** Rendering, positioning and picking share this one bounded support lookup. */
    public static double rise(BlockGetter world, BlockPos owner) {
        if (world == null || owner == null
                || world instanceof ServerLevel server && !server.getServer().isSameThread()) return 0;
        var pos = owner.above();
        return Math.max(0, rise(world, pos, JoineryBlock.read(world, pos)));
    }

    /** Return -1 for an unsuitable support. Never read neighbouring chunks to resolve a state. */
    public static double rise(BlockState support) {
        return rise(null, null, support);
    }

    static double rise(BlockGetter world, BlockPos pos, BlockState support) {
        if (support == null || support.isAir()) return -1;
        if (support.getBlock() instanceof CofferedCeilingBlock) return CofferedCeilingBlock.deck(support.getValue(BlockStateProperties.LAYERS));
        if (support.getBlock() instanceof PanellingBlock) return veneer(support);
        int depth = LayerSupport.depth(support);
        if (depth != 0) {
            Boolean top = LayerSupport.top(support);
            if (top != null) return top ? (8 - depth) / 8d : 0;
        }

        var id = BuiltInRegistries.BLOCK.getKey(support.getBlock());
        if (id.getNamespace().equals("erydon")) {
            String path = id.getPath();
            if (path.startsWith("cover_") && support.hasProperty(BlockStateProperties.FACING)) {
                return support.getValue(BlockStateProperties.FACING) == Direction.UP ? COVER : -1;
            }
            // An ERYDON cornice and cover can share a cell. Its state no longer
            // identifies the cover. Test the centre of its actual selection skin.
            if (path.equals("cornice_assembly")) {
                if (world == null || pos == null
                        || world instanceof ServerLevel server && !server.getServer().isSameThread()) return -1;
                var centre = Vec3.atBottomCenterOf(pos);
                var hit = support.getShape(world, pos).clip(centre.add(0, -.1, 0), centre.add(0, 1.1, 0), pos);
                return hit != null && Math.abs(hit.getLocation().y - centre.y - 15.99 / 16) < 1e-6 ? COVER : -1;
            }
            if (path.contains("ceiling_coffered_")) return coffer(path, support);
            if (path.endsWith("_layer_multiface") && depth != 0
                    && support.hasProperty(BlockStateProperties.UP) && support.hasProperty(BlockStateProperties.DOWN)) {
                return veneer(support);
            }
        }
        if (support.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.DOWN)) return 0;

        // Top slabs and compatible third-party layers, including nonuniform
        // thicknesses. Reject upright boards and partial overhead shapes.
        if (!support.hasProperty(BlockStateProperties.SLAB_TYPE) && !support.hasProperty(BlockStateProperties.LAYERS)
                && support.getBlock().getStateDefinition().getProperty("layer") == null
                && support.getBlock().getStateDefinition().getProperty("layers") == null) return -1;
        var shape = support.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (shape.isEmpty()) return -1;
        double y = shape.min(Direction.Axis.Y);
        if (y < 0 || y >= 1) return -1;
        var slab = Shapes.box(0, y, 0, 1, 1, 1);
        return Shapes.joinIsNotEmpty(slab, shape, BooleanOp.NOT_SAME) ? -1 : y;
    }

    /** The ring bridges Byzantine petals. A small central collar reaches the flat panel behind them. */
    public static double backing(double rise) {
        return rise == PETALS ? 15d / 16 - PETALS : 0;
    }

    /** Aiming at an upper veneer from the side can hit its invisible centre post first. */
    public static boolean helper(BlockState state) {
        if (state == null || !state.hasProperty(BlockStateProperties.UP) || !state.getValue(BlockStateProperties.UP)
                || !state.hasProperty(BlockStateProperties.DOWN) || state.getValue(BlockStateProperties.DOWN)) return false;
        int depth = LayerSupport.depth(state);
        if (depth == 0 || depth == 8) return false;
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return id.getNamespace().equals("erydon") && id.getPath().endsWith("_layer_multiface")
                && veneer(state) > 0;
    }

    private static double coffer(String path, BlockState support) {
        // ERYDON uses the low nibble of "unused" (u00..uff) for straight
        // stems and the high nibble for corners. Both can reach the rim.
        var mask = support.getBlock().getStateDefinition().getProperty("unused");
        String encoded = mask != null && support.getValue(mask) instanceof StringRepresentable value
                ? value.getSerializedName() : "u00";
        boolean corner = encoded.length() == 3 && encoded.charAt(1) != '0';
        boolean straight = encoded.length() == 3 && encoded.charAt(2) != '0';
        if (path.contains("ceiling_coffered_modern_") && (straight || corner)) {
            return path.startsWith("ceiling_coffered_") ? 14.5 / 16 : 14d / 16;
        }
        if (path.contains("ceiling_coffered_byzantine_") || path.contains("ceiling_coffered_guilloche_")) {
            // Lowest contact of the 12 cm rim with each rotated moulding.
            if (corner) return 13.5 / 16;
            if (straight) return 13.51656 / 16;
            return PETALS;
        }
        return DECK;
    }

    private static boolean covers(BlockState state, Direction face) {
        if (state.getBlock() instanceof PanellingBlock) return PanellingBlock.covers(state, face);
        var property = PipeBlock.PROPERTY_BY_DIRECTION.get(face);
        return state.hasProperty(property) && state.getValue(property);
    }

    private static double veneer(BlockState state) {
        // Resolve actual panels so a targeting post cannot hold a light.
        if (covers(state, Direction.DOWN)) return 0;
        int layers = LayerSupport.depth(state);
        if (layers >= 4) {
            boolean north = covers(state, Direction.NORTH), south = covers(state, Direction.SOUTH);
            boolean east = covers(state, Direction.EAST), west = covers(state, Direction.WEST);
            if (north && south || east && west) return 0;
            if (north || south || east || west) return layers == 4 ? -1 : 0;
        }
        return covers(state, Direction.UP) ? (8 - layers) / 8d : -1;
    }
}

package dev.oculifelis.hyphae;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * Rooted dirt webbed with pale hyphae (stages 5-7). Its top blends into the grass beside it: a side property is set
 * when the block on that side is in hyphae:blends_into, and a corner property when only the diagonal is, so the
 * model can lay a grass fringe over that edge or corner. Corners refresh when a side neighbour changes, since
 * updateShape only fires for direct neighbours. grassy records whether the web laid it over grass, so it turns back into
 * grass rather than dirt when the web fades.
 */
public class WebbedSoilBlock extends Block {
    public static final BooleanProperty NORTH = BooleanProperty.create("north");
    public static final BooleanProperty EAST = BooleanProperty.create("east");
    public static final BooleanProperty SOUTH = BooleanProperty.create("south");
    public static final BooleanProperty WEST = BooleanProperty.create("west");
    public static final BooleanProperty NORTH_WEST = BooleanProperty.create("north_west");
    public static final BooleanProperty NORTH_EAST = BooleanProperty.create("north_east");
    public static final BooleanProperty SOUTH_EAST = BooleanProperty.create("south_east");
    public static final BooleanProperty SOUTH_WEST = BooleanProperty.create("south_west");
    public static final BooleanProperty GRASSY = BooleanProperty.create("grassy");

    public WebbedSoilBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(NORTH, false).setValue(EAST, false).setValue(SOUTH, false)
                .setValue(WEST, false).setValue(NORTH_WEST, false).setValue(NORTH_EAST, false)
                .setValue(SOUTH_EAST, false).setValue(SOUTH_WEST, false).setValue(GRASSY, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, NORTH_WEST, NORTH_EAST, SOUTH_EAST, SOUTH_WEST, GRASSY);
    }

    /** The state with every edge and corner set from the blocks around pos. Code that places soil calls this. */
    public static BlockState blend(BlockState state, BlockGetter level, BlockPos pos) {
        boolean n = grass(level, pos.north()), e = grass(level, pos.east());
        boolean s = grass(level, pos.south()), w = grass(level, pos.west());
        return state.setValue(NORTH, n).setValue(EAST, e).setValue(SOUTH, s).setValue(WEST, w)
                .setValue(NORTH_WEST, !n && !w && grass(level, pos.north().west()))
                .setValue(NORTH_EAST, !n && !e && grass(level, pos.north().east()))
                .setValue(SOUTH_EAST, !s && !e && grass(level, pos.south().east()))
                .setValue(SOUTH_WEST, !s && !w && grass(level, pos.south().west()));
    }

    private static boolean grass(BlockGetter level, BlockPos pos) {
        return level.getBlockState(pos).is(Hyphae.BLENDS_INTO);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return blend(defaultBlockState(), context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        return direction.getAxis().isHorizontal() ? blend(state, level, pos) : state;
    }
}

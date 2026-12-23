package dev.oculifelis.hyphae;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Fungal threads lying on the ground between linked trees (stages 2-4: thin, thick, raised). A laid thread draws a
 * strand only toward the neighbours its link's route runs to (Threads.route): the four sides, and the four corners,
 * where the strand runs out to the shared corner so a diagonal run reads as one slanted line instead of a staircase.
 * A side lets go when the block there stops being in hyphae:threads_connect_to (other threads and logs by default);
 * a corner lets go when the thread it reaches toward is removed. A thread placed by hand joins every such block on its
 * four sides. With no arm set it shows the lone centre piece. No collision, breaks at a touch, and drops off when the
 * block under it goes.
 */
public class ThreadBlock extends Block {
    public static final BooleanProperty NORTH = BooleanProperty.create("north");
    public static final BooleanProperty EAST = BooleanProperty.create("east");
    public static final BooleanProperty SOUTH = BooleanProperty.create("south");
    public static final BooleanProperty WEST = BooleanProperty.create("west");
    public static final BooleanProperty NORTH_EAST = BooleanProperty.create("northeast");
    public static final BooleanProperty SOUTH_EAST = BooleanProperty.create("southeast");
    public static final BooleanProperty SOUTH_WEST = BooleanProperty.create("southwest");
    public static final BooleanProperty NORTH_WEST = BooleanProperty.create("northwest");

    /** The eight ways a strand can leave a thread: four sides and four corners. */
    public enum Arm {
        N(0, -1), NE(1, -1), E(1, 0), SE(1, 1), S(0, 1), SW(-1, 1), W(-1, 0), NW(-1, -1);

        public final int dx, dz;

        Arm(int dx, int dz) {
            this.dx = dx;
            this.dz = dz;
        }

        public BooleanProperty property() {
            return switch (this) {
                case N -> NORTH;
                case NE -> NORTH_EAST;
                case E -> EAST;
                case SE -> SOUTH_EAST;
                case S -> SOUTH;
                case SW -> SOUTH_WEST;
                case W -> WEST;
                case NW -> NORTH_WEST;
            };
        }

        public boolean diagonal() {
            return dx != 0 && dz != 0;
        }

        public Arm opposite() {
            return of(-dx, -dz);
        }

        /** The arm toward the neighbour at (dx, dz), each -1, 0 or 1 and not both 0. */
        public static Arm of(int dx, int dz) {
            for (Arm a : values()) if (a.dx == dx && a.dz == dz) return a;
            throw new IllegalArgumentException(dx + "," + dz);
        }

        public static Arm of(Direction d) {
            return of(d.getStepX(), d.getStepZ());
        }
    }

    private final VoxelShape shape;

    public ThreadBlock(Properties properties, double height) {
        super(properties);
        this.shape = Block.column(16.0, 0.0, height);
        BlockState st = stateDefinition.any();
        for (Arm a : Arm.values()) st = st.setValue(a.property(), false);
        registerDefaultState(st);
    }

    public static BooleanProperty side(Direction d) {
        return switch (d) {
            case NORTH -> NORTH;
            case EAST -> EAST;
            case SOUTH -> SOUTH;
            default -> WEST;
        };
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, NORTH_EAST, SOUTH_EAST, SOUTH_WEST, NORTH_WEST);
    }

    /** The state with the given arms added. */
    public static BlockState withArms(BlockState state, java.util.Set<Arm> arms) {
        for (Arm a : arms) state = state.setValue(a.property(), true);
        return state;
    }

    /** The state with every side set from the blocks around pos, for a thread placed by hand. */
    public static BlockState connect(BlockState state, BlockGetter level, BlockPos pos) {
        for (Direction d : Direction.Plane.HORIZONTAL) state = state.setValue(side(d), joins(level, pos.relative(d)));
        return state;
    }

    private static boolean joins(BlockGetter level, BlockPos pos) {
        return level.getBlockState(pos).is(Hyphae.THREADS_CONNECT_TO);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return connect(defaultBlockState(), context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        if (direction == Direction.DOWN) return canSurvive(state, level, pos) ? state : Blocks.AIR.defaultBlockState();
        if (direction.getAxis().isHorizontal() && !neighbor.is(Hyphae.THREADS_CONNECT_TO)) return state.setValue(side(direction), false);
        return state;
    }

    /** A removed thread takes back the corner arms its diagonal neighbours reached toward it. */
    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
        super.affectNeighborsAfterRemoval(state, level, pos, moved);
        if (level.getBlockState(pos).is(Hyphae.THREADS_CONNECT_TO)) return;
        for (Arm a : Arm.values()) {
            if (!a.diagonal()) continue;
            BlockPos n = pos.offset(a.dx, 0, a.dz);
            BlockState there = level.getBlockState(n);
            BooleanProperty back = a.opposite().property();
            if (there.getBlock() instanceof ThreadBlock && there.getValue(back)) level.setBlock(n, there.setValue(back, false), Block.UPDATE_CLIENTS);
        }
    }
}

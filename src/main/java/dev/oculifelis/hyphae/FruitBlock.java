package dev.oculifelis.hyphae;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A fungus fruiting on something the web rots. shape is how it grows, face the side of the rotting thing it grows out
 * of (up for on top, down for on top of the low heap of a mob's remains, where it is drawn lower), glow whether it glows at night, cap the colour of its cap and gills the colour of its mating type. Only the rot places it; it
 * drops nothing and goes when the block it grows from goes. Using it with an empty hand names the fungus.
 */
public class FruitBlock extends Block {
    public static final EnumProperty<Fungus.Shape> SHAPE = EnumProperty.create("shape", Fungus.Shape.class);
    public static final EnumProperty<Direction> FACE = EnumProperty.create("face", Direction.class,
            Direction.UP, Direction.DOWN, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);
    public static final EnumProperty<DyeColor> CAP = EnumProperty.create("cap", DyeColor.class);
    public static final EnumProperty<DyeColor> GILLS = EnumProperty.create("gills", DyeColor.class);

    /** Glows at night: its gills, spots and pale edges are drawn at full light. */
    public static final BooleanProperty GLOW = BooleanProperty.create("glow");

    public FruitBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(SHAPE, Fungus.Shape.DOMED_CAP).setValue(FACE, Direction.UP)
                .setValue(CAP, DyeColor.BROWN).setValue(GILLS, DyeColor.WHITE).setValue(GLOW, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SHAPE, FACE, CAP, GILLS, GLOW);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return FruitShapes.get(state.getValue(SHAPE), state.getValue(FACE));
    }

    /** The block it grows out of is still there. */
    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return !level.getBlockState(pos.relative(support(state))).isAir();
    }

    private static Direction support(BlockState state) {
        Direction face = state.getValue(FACE);
        return face == Direction.DOWN ? Direction.DOWN : face.getOpposite();
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighbourPos, BlockState neighbourState, RandomSource random) {
        if (direction == support(state) && !canSurvive(state, level, pos)) return Blocks.AIR.defaultBlockState();
        return state;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            Rot.fruitAt(server, pos).ifPresent(f -> {
                Component name = Rot.fungusName(f.fungus(), Rot.plainName(server, f.fungus()));
                Component mating = f.mating().map(Breeding::typeName).orElse(Component.translatable("hyphae.mating.none"));
                player.sendOverlayMessage(Component.translatable(f.child() ? "hyphae.fruit.child" : "hyphae.fruit.wild", name, mating));
            });
        }
        return InteractionResult.SUCCESS;
    }
}

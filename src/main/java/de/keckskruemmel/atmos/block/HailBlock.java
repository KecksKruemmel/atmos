package de.keckskruemmel.atmos.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class HailBlock extends Block {
	public static final IntegerProperty LAYERS = IntegerProperty.create("layers", 1, 2);
	private static final VoxelShape[] SHAPES = {Block.box(0, 0, 0, 16, 1, 16), Block.box(0, 0, 0, 16, 2, 16)};

	public HailBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(LAYERS, 1));
	}

	@Override
	public void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(LAYERS);
	}

	@Override
	public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPES[state.getValue(LAYERS) - 1];
	}

	@Override
	public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	@Override
	public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		BlockPos below = pos.below();
		BlockState ground = level.getBlockState(below);
		return !ground.is(BlockTags.LEAVES) && !ground.is(Blocks.ICE) && ground.isFaceSturdy(level, below, Direction.UP);
	}

	@Override
	public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level, BlockPos pos, BlockPos neighbor) {
		return canSurvive(state, level, pos) ? state : Blocks.AIR.defaultBlockState();
	}

	@Override
	public boolean isRandomlyTicking(BlockState state) {
		return true;
	}

	@Override
	public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		float warmth = de.keckskruemmel.atmos.sim.Season.temperature(level.getBiome(pos).value());
		double chance = level.getBrightness(LightLayer.BLOCK, pos) > 11 ? 1 : warmth < 0.15f ? 0 : 0.2 + 0.6 * Math.min(1, warmth);
		if (random.nextDouble() >= chance) {
			return;
		}
		int layers = state.getValue(LAYERS);
		if (layers > 1) {
			level.setBlock(pos, state.setValue(LAYERS, layers - 1), Block.UPDATE_ALL);
		} else {
			level.removeBlock(pos, false);
		}
	}
}

package de.keckskruemmel.atmos.block;

import java.util.Map;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class ShelterFixtureBlock extends HorizontalDirectionalBlock {
	public enum Fixture {
		SHELF(Block.box(0, 0, 4, 16, 16, 16), false),
		CANISTERS(Block.box(1, 0, 5, 15, 13, 13), false),
		VENTILATOR(Block.box(1, 0, 1, 15, 16, 15), false),
		EXIT_SIGN(Block.box(1, 4, 14, 15, 12, 16), true),
		FIRST_AID(Block.box(2, 1, 11, 14, 15, 16), true);

		final Map<Direction, VoxelShape> shapes;
		final boolean onWall;

		Fixture(VoxelShape north, boolean onWall) {
			this.shapes = Shapes.rotateHorizontal(north);
			this.onWall = onWall;
		}
	}

	public static final MapCodec<ShelterFixtureBlock> CODEC = simpleCodec(p -> new ShelterFixtureBlock(p, Fixture.SHELF));
	private final Fixture fixture;

	public ShelterFixtureBlock(Properties props, Fixture fixture) {
		super(props);
		this.fixture = fixture;
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return fixture.shapes.get(state.getValue(FACING));
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction face = context.getClickedFace();
		Direction facing = fixture.onWall && face.getAxis().isHorizontal() ? face : context.getHorizontalDirection().getOpposite();
		BlockState state = defaultBlockState().setValue(FACING, facing);
		return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		if (!fixture.onWall) {
			return true;
		}
		BlockPos wall = pos.relative(state.getValue(FACING).getOpposite());
		return level.getBlockState(wall).isFaceSturdy(level, wall, state.getValue(FACING));
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
			BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		return fixture.onWall && direction == state.getValue(FACING).getOpposite() && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : state;
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(FACING)));
	}
}

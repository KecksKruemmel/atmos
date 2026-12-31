package de.keckskruemmel.atmos.sim;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class NetherEffects {
	private static final int REACH = 12, HEIGHT = 6, HOT = 4, MAX_LIT = 96;
	private static final int GROW_REACH = 24, GROW_HEIGHT = 8, WART_SAMPLES = 60;
	private static final Map<BlockPos, Long> LIT = new HashMap<>();

	private NetherEffects() {
	}

	public static void spreadFire(ServerLevel level, BlockPos center, RandomSource rnd) {
		if (!level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOFIRETICK)) {
			return;
		}
		List<BlockPos> fires = new ArrayList<>();
		int wild = 0;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-REACH, -HEIGHT, -REACH), center.offset(REACH, HEIGHT, REACH))) {
			if (level.getBlockState(pos).getBlock() instanceof BaseFireBlock) {
				BlockPos fire = pos.immutable();
				fires.add(fire);
				if (!LIT.containsKey(fire)) {
					wild++;
				}
			}
		}
		if (wild < HOT) {
			return;
		}
		for (int i = Math.min(4, 1 + wild / 8); i > 0 && LIT.size() < MAX_LIT; i--) {
			BlockPos side = fires.get(rnd.nextInt(fires.size())).relative(Direction.Plane.HORIZONTAL.getRandomDirection(rnd));
			for (BlockPos pos : new BlockPos[] {side, side.above(), side.below()}) {
				if (canLight(level, pos)) {
					level.setBlock(pos, BaseFireBlock.getState(level, pos), Block.UPDATE_ALL);
					LIT.put(pos, level.getGameTime() + 400 + rnd.nextInt(400));
					break;
				}
			}
		}
	}

	private static boolean canLight(ServerLevel level, BlockPos pos) {
		if (!level.getBlockState(pos).isAir() || !BaseFireBlock.getState(level, pos).canSurvive(level, pos) || NetherWeather.roofed(level, pos)) {
			return false;
		}
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 4, 1))) {
			if (level.getBlockState(near).ignitedByLava()) {
				return false;
			}
		}
		return true;
	}

	public static void burnOut(ServerLevel level, boolean all) {
		long now = level.getGameTime();
		LIT.entrySet().removeIf(e -> {
			if (!all && (now < e.getValue() || !level.isLoaded(e.getKey()))) {
				return false;
			}
			if (level.getBlockState(e.getKey()).getBlock() instanceof BaseFireBlock) {
				level.removeBlock(e.getKey(), false);
			}
			return true;
		});
	}

	public static void grow(ServerLevel level, BlockPos center, RandomSource rnd) {
		for (int i = 0; i < WART_SAMPLES; i++) {
			BlockPos pos = center.offset(rnd.nextInt(2 * GROW_REACH + 1) - GROW_REACH, rnd.nextInt(2 * GROW_HEIGHT + 1) - GROW_HEIGHT,
					rnd.nextInt(2 * GROW_REACH + 1) - GROW_REACH);
			if (!level.isLoaded(pos)) {
				continue;
			}
			BlockState state = level.getBlockState(pos);
			if (state.is(Blocks.NETHER_WART)) {
				int age = state.getValue(NetherWartBlock.AGE);
				if (age < NetherWartBlock.MAX_AGE && open(level, pos)) {
					level.setBlock(pos, state.setValue(NetherWartBlock.AGE, age + 1), Block.UPDATE_CLIENTS);
				}
			} else if (i == 0) {
				growWild(level, pos, state, rnd);
			}
		}
	}

	private static void growWild(ServerLevel level, BlockPos pos, BlockState state, RandomSource rnd) {
		boolean vine = state.is(Blocks.WEEPING_VINES) || state.is(Blocks.TWISTING_VINES);
		boolean ground = state.is(BlockTags.NYLIUM) || state.is(Blocks.CRIMSON_FUNGUS) || state.is(Blocks.WARPED_FUNGUS);
		if ((vine || ground && open(level, pos)) && state.getBlock() instanceof BonemealableBlock plant
				&& plant.isValidBonemealTarget(level, pos, state, false) && plant.isBonemealSuccess(level, rnd, pos, state)) {
			plant.performBonemeal(level, rnd, pos, state);
		}
	}

	private static boolean open(ServerLevel level, BlockPos pos) {
		for (int i = 1; i <= 6; i++) {
			BlockState above = level.getBlockState(pos.above(i));
			if (above.isCollisionShapeFullBlock(level, pos.above(i)) && !above.is(BlockTags.WART_BLOCKS) && !above.is(Blocks.SHROOMLIGHT)) {
				return false;
			}
		}
		return true;
	}
}

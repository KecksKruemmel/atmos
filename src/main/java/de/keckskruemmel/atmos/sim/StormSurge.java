package de.keckskruemmel.atmos.sim;

import java.util.List;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;

public final class StormSurge {
	static final int SEEDS = 24, CHECKS = 192, PLACE = 48, DRAIN = 64;
	static final int RADIUS = 64, MAX = 30000, QUEUE = 8192;
	static final double SURGE_WIND = 100, BLOCKS_PER_KMH = 1 / 30.0, MAX_RISE = 6;
	static final int UPWIND = 48;
	private static final LongArrayFIFOQueue FRONT = new LongArrayFIFOQueue();

	private StormSurge() {
	}

	public static void tick(WeatherState st, ServerLevel level, List<ServerPlayer> players, Snapshot snap, RandomSource rnd) {
		boolean active = st.on(Setting.STORM_SURGE) && !snap.hurricanes.isEmpty();
		if (active) {
			flood(st, level, players, snap, rnd);
		} else {
			FRONT.clear();
		}
		drain(st, level, snap, active);
	}

	public static double rise(ServerLevel level, Snapshot snap, double x, double z) {
		double[] w = snap.hurricaneWind(x, z);
		double speed = snap.hurricaneForce(x, z), len = Math.hypot(w[0], w[1]) + 1e-6;
		if (speed <= SURGE_WIND) {
			return 0;
		}
		double h = Math.min(MAX_RISE, (speed - SURGE_WIND) * BLOCKS_PER_KMH);
		BlockPos upwind = BlockPos.containing(x - w[0] / len * UPWIND, level.getSeaLevel(), z - w[1] / len * UPWIND);
		return level.getBiome(upwind).is(BiomeTags.IS_OCEAN) ? h : h * 0.3;
	}

	private static void flood(WeatherState st, ServerLevel level, List<ServerPlayer> players, Snapshot snap, RandomSource rnd) {
		for (ServerPlayer p : players) {
			if (!HurricaneEffects.near(snap, p.getX(), p.getZ(), Hurricane.RADIUS * 0.6 + RADIUS)) {
				continue;
			}
			for (int i = 0; i < SEEDS && FRONT.size() < QUEUE; i++) {
				int x = (int) Math.floor(p.getX() + (rnd.nextDouble() * 2 - 1) * RADIUS), z = (int) Math.floor(p.getZ() + (rnd.nextDouble() * 2 - 1) * RADIUS);
				if (level.hasChunkAt(new BlockPos(x, level.getSeaLevel(), z))) {
					FRONT.enqueue(BlockPos.asLong(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z));
				}
			}
		}
		int placed = 0;
		for (int i = 0; i < CHECKS && placed < PLACE && !FRONT.isEmpty(); i++) {
			if (place(st, level, snap, BlockPos.of(FRONT.dequeueLong()))) {
				placed++;
			}
		}
	}

	private static boolean place(WeatherState st, ServerLevel level, Snapshot snap, BlockPos pos) {
		if (st.surge.size() >= MAX || pos.getY() < level.getSeaLevel() || !level.hasChunkAt(pos)
				|| pos.getY() >= level.getSeaLevel() + rise(level, snap, pos.getX() + 0.5, pos.getZ() + 0.5)) {
			return false;
		}
		BlockState here = level.getBlockState(pos);
		FluidState fluid = here.getFluidState();
		boolean free = here.isAir() || here.canBeReplaced() && fluid.isEmpty() && !here.is(Blocks.SNOW) || here.is(Blocks.WATER) && !fluid.isSource();
		if (!free) {
			return false;
		}
		BlockState below = level.getBlockState(pos.below());
		boolean onSurge = st.surge.contains(pos.below().asLong());
		if (below.isAir() || !below.getFluidState().isEmpty() && !onSurge || !onSurge && !touchesWater(level, pos)) {
			return false;
		}
		level.setBlock(pos, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
		st.surge.add(pos.asLong());
		if (FRONT.size() < QUEUE) {
			FRONT.enqueue(pos.above().asLong());
			for (Direction d : Direction.Plane.HORIZONTAL) {
				FRONT.enqueue(pos.relative(d).asLong());
				FRONT.enqueue(pos.relative(d).below().asLong());
			}
		}
		return true;
	}

	private static boolean touchesWater(ServerLevel level, BlockPos pos) {
		for (Direction d : Direction.Plane.HORIZONTAL) {
			BlockPos n = pos.relative(d);
			if (level.getFluidState(n).is(FluidTags.WATER) || level.getFluidState(n.below()).is(FluidTags.WATER)) {
				return true;
			}
		}
		return false;
	}

	private static void drain(WeatherState st, ServerLevel level, Snapshot snap, boolean active) {
		LongLinkedOpenHashSet surge = st.surge;
		for (int i = Math.min(DRAIN, surge.size()); i > 0; i--) {
			long packed = surge.removeLastLong();
			BlockPos pos = BlockPos.of(packed);
			if (!level.hasChunkAt(pos) || active && pos.getY() < level.getSeaLevel() + rise(level, snap, pos.getX() + 0.5, pos.getZ() + 0.5)) {
				surge.addAndMoveToFirst(packed);
				continue;
			}
			BlockState state = level.getBlockState(pos);
			if (state.is(Blocks.WATER) && state.getFluidState().isSource()) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			}
		}
	}

	public static boolean nearSurge(ServerLevel level, BlockPos pos) {
		if (level.dimension() != Level.OVERWORLD) {
			return false;
		}
		LongLinkedOpenHashSet surge = WeatherState.get(level).surge;
		if (surge.isEmpty()) {
			return false;
		}
		for (Direction d : Direction.Plane.HORIZONTAL) {
			if (surge.contains(pos.relative(d).asLong())) {
				return true;
			}
		}
		return false;
	}
}

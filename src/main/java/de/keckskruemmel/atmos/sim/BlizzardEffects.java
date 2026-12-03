package de.keckskruemmel.atmos.sim;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

public final class BlizzardEffects {
	static final int DRIFTS = 16, RADIUS = 16;
	static final int LEE = 4;
	static final int WARM_LIGHT = 11;
	static final int FREEZE = 3;
	static final int MELT_PER_TICK = 2, MAX_TRACKED = 20000;

	private BlizzardEffects() {
	}

	public static void tick(WeatherState st, ServerLevel level, List<ServerPlayer> players, Snapshot snap, RandomSource rnd) {
		melt(st, level, snap);
		int mode = st.get(Setting.BLIZZARD);
		if (mode == 0 || snap.blizzards.isEmpty()) {
			return;
		}
		for (ServerPlayer p : players) {
			if (snap.blizzard(p.getX(), p.getZ()) <= 0) {
				continue;
			}
			for (int i = 0; i < DRIFTS; i++) {
				int x = (int) Math.floor(p.getX() + (rnd.nextDouble() * 2 - 1) * RADIUS), z = (int) Math.floor(p.getZ() + (rnd.nextDouble() * 2 - 1) * RADIUS);
				drift(st, level, snap, x, z, rnd);
			}
			if (mode >= 2) {
				freeze(level, p, snap.blizzard(p.getX(), p.getZ()));
			}
		}
	}

	static void freeze(ServerLevel level, ServerPlayer p, double strength) {
		if (strength >= 0.3 && p.canFreeze() && !protectedFromCold(level, p)) {
			p.setTicksFrozen(Math.min(p.getTicksRequiredToFreeze() + 2, p.getTicksFrozen() + FREEZE));
		}
	}

	public static boolean protectedFromCold(ServerLevel level, ServerPlayer p) {
		BlockPos eye = BlockPos.containing(p.getX(), p.getEyeY(), p.getZ());
		return !level.canSeeSky(eye) || level.getBrightness(LightLayer.BLOCK, p.blockPosition()) >= WARM_LIGHT
				|| level.getBrightness(LightLayer.BLOCK, eye) >= WARM_LIGHT;
	}

	private static int ground(ServerLevel level, int x, int z) {
		int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
		return level.getBlockState(new BlockPos(x, top - 1, z)).is(Blocks.SNOW) ? top - 1 : top;
	}

	public static int target(ServerLevel level, int x, int z, int here, double windX, double windZ) {
		int target = 1;
		for (int k = 1; k <= LEE; k++) {
			int h = ground(level, x - (int) Math.round(windX * k), z - (int) Math.round(windZ * k)) - here;
			if (h >= 1) {
				target = Math.max(target, Math.min(8, 3 * h) - 2 * (k - 1));
			}
		}
		return target;
	}

	private static void drift(WeatherState st, ServerLevel level, Snapshot snap, int x, int z, RandomSource rnd) {
		double b = snap.blizzard(x + 0.5, z + 0.5);
		if (b < 0.2 || !level.hasChunkAt(new BlockPos(x, level.getSeaLevel(), z))) {
			return;
		}
		int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
		if (top <= level.getMinY()) {
			return;
		}
		BlockPos below = new BlockPos(x, top - 1, z);
		BlockState state = level.getBlockState(below);
		BlockPos at = state.is(Blocks.SNOW) ? below : below.above();
		int layers = state.is(Blocks.SNOW) ? state.getValue(SnowLayerBlock.LAYERS) : 0;
		if (layers == 0 && !Blocks.SNOW.defaultBlockState().canSurvive(level, at) || level.getBrightness(LightLayer.BLOCK, at) >= 10) {
			return;
		}
		double[] w = snap.wind(x + 0.5, z + 0.5);
		double len = Math.sqrt(w[0] * w[0] + w[1] * w[1]) + 1e-6;
		int target = target(level, x, z, at.getY(), w[0] / len, w[1] / len);
		if (layers >= target || rnd.nextDouble() > (target == 1 ? 0.25 : 0.7) * b) {
			return;
		}
		level.setBlock(at, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers + 1), Block.UPDATE_ALL);
		if (st.drifts.size() < MAX_TRACKED && level.getBiome(at).value().warmEnoughToRain(at, level.getSeaLevel())) {
			st.drifts.add(at.asLong());
		}
	}

	private static void melt(WeatherState st, ServerLevel level, Snapshot snap) {
		for (int i = 0; i < MELT_PER_TICK && !st.drifts.isEmpty(); i++) {
			long packed = st.drifts.removeFirstLong();
			BlockPos pos = BlockPos.of(packed);
			if (!level.hasChunkAt(pos) || snap.blizzard(pos.getX(), pos.getZ()) > 0.05) {
				st.drifts.add(packed);
				continue;
			}
			BlockState state = level.getBlockState(pos);
			if (!state.is(Blocks.SNOW)) {
				continue;
			}
			int layers = state.getValue(SnowLayerBlock.LAYERS);
			if (layers > 1) {
				level.setBlock(pos, state.setValue(SnowLayerBlock.LAYERS, layers - 1), Block.UPDATE_ALL);
				st.drifts.add(packed);
			} else {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			}
		}
	}
}

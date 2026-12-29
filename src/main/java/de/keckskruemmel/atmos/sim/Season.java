package de.keckskruemmel.atmos.sim;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

public final class Season {
	public static final int SPRING = 0, SUMMER = 1, AUTUMN = 2, WINTER = 3;
	public static final String[] NAMES = {"spring", "summer", "autumn", "winter"};
	public static final int[] DAYS = {4, 8, 16, 32};
	public static final float SNOW_BELOW = 0.15f;

	public static volatile float serverYear = -1, clientYear = -1;
	public static volatile Thread serverThread, clientThread;

	private Season() {
	}

	public static float year(WeatherState st, long dayTime) {
		if (!st.on(Setting.SEASONS) || !st.on(Setting.OVERWORLD_WEATHER)) {
			return -1;
		}
		double days = DAYS[st.get(Setting.SEASON_LENGTH)];
		double y = (dayTime / 24000.0 + st.seasonShift + days / 2) / (days * 4);
		return (float) (y - Math.floor(y));
	}

	public static int of(float year) {
		return Math.min(3, (int) (year * 4));
	}

	public static int day(float year, int days) {
		return Math.min(days, 1 + (int) ((year * 4 - of(year)) * days));
	}

	public static double warmth(float year) {
		return year < 0 ? 0 : Math.cos(2 * Math.PI * (year - 0.375));
	}

	public static float shift(float year, float base) {
		if (year < 0) {
			return 0;
		}
		double w = warmth(year);
		double s = w > 0 ? 0.2 * w : w;
		return (float) (s * (base > 0.9f ? 0.4 : 1));
	}

	public static float here() {
		Thread t = Thread.currentThread();
		return t == serverThread ? serverYear : t == clientThread ? clientYear : -1;
	}

	public static float temperature(Biome b) {
		return b.getBaseTemperature() + shift(serverYear, b.getBaseTemperature());
	}

	public static void thaw(ServerLevel level, BlockPos pos) {
		if (serverYear < 0) {
			return;
		}
		BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos);
		Biome biome = level.getBiome(top).value();
		if (biome.getBaseTemperature() <= SNOW_BELOW || !biome.warmEnoughToRain(top, level.getSeaLevel())) {
			return;
		}
		BlockPos at = level.getBlockState(top).is(Blocks.SNOW) ? top : top.below();
		BlockState snow = level.getBlockState(at);
		if (snow.is(Blocks.SNOW)) {
			int layers = snow.getValue(SnowLayerBlock.LAYERS);
			level.setBlockAndUpdate(at, layers > 1 ? snow.setValue(SnowLayerBlock.LAYERS, layers - 1) : Blocks.AIR.defaultBlockState());
			return;
		}
		BlockPos below = top.below();
		if (level.getBlockState(below).is(Blocks.ICE) && touchesWater(level, below)) {
			level.setBlockAndUpdate(below, Blocks.WATER.defaultBlockState());
		}
	}

	private static boolean touchesWater(ServerLevel level, BlockPos ice) {
		for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
			if (d != net.minecraft.core.Direction.UP && level.getFluidState(ice.relative(d)).is(net.minecraft.tags.FluidTags.WATER)) {
				return true;
			}
		}
		return false;
	}
}

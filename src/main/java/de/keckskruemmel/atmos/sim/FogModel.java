package de.keckskruemmel.atmos.sim;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

public final class FogModel {
	static final int VALLEY_RING = 40, WATER_RING_NEAR = 12, WATER_RING_FAR = 28;
	static final int[] SEA_STEPS = {60, 120, 180, 240, 300};
	static final double VALLEY_DEPTH = 10;

	private FogModel() {
	}

	public static double density(WeatherState st, ServerLevel level, Snapshot snap, ServerPlayer p) {
		if (!st.on(Setting.FOG)) {
			return 0;
		}
		double x = p.getX(), z = p.getZ();
		Biome biome = level.getBiome(p.blockPosition()).value();
		if (biome.getBaseTemperature() > 1.5f) {
			return 0;
		}
		int ground = ground(level, (int) Math.floor(x), (int) Math.floor(z));
		if (ground == Integer.MIN_VALUE) {
			return 0;
		}
		double depth = ground - p.getY();
		if (depth > 8) {
			return 0;
		}
		double lift = clamp(1 - (p.getY() - ground - 18) / 30);
		double[] w = snap.wind(x, z);
		double speed = Math.sqrt(w[0] * w[0] + w[1] * w[1]), rain = snap.precip(x, z);
		double morning = morning(level.getDayTime());
		double night = 0.6 + 0.4 * morning;
		double patch = 0.75 + 0.5 * Noise.fbm(x / 200 + snap.time * 0.0004, z / 200);
		double clear = 1 - Math.min(1, snap.clouds(x, z)[0] * 1.5), dry = 1 - Math.min(1, rain * 8);
		double local = Math.max(valley(level, (int) Math.floor(x), (int) Math.floor(z), ground), water(level, (int) Math.floor(x), (int) Math.floor(z), ground));
		double morningFog = morningFog(morning, clear * dry, speed, local * patch);
		double sea = seaFog(oceanUpwind(level, x, z, w, speed), ground - level.getSeaLevel(), speed, rain, night * patch);
		double fog = 1 - (1 - morningFog) * (1 - sea) * (1 - weather(snap, x, z));
		return fog * lift * (level.canSeeSky(BlockPos.containing(x, p.getEyeY(), z)) ? 1 : 0.35);
	}

	public static double morning(long dayTime) {
		long d = dayTime % 24000;
		if (d >= 21000) {
			return Math.min(1, (d - 21000) / 2500.0);
		}
		return d <= 1000 ? 1 : d < 4000 ? 1 - (d - 1000) / 3000.0 : 0;
	}

	public static double morningFog(double morning, double clearDry, double windKmh, double local) {
		return 0.9 * morning * clearDry * clamp((60 - windKmh) / 40) * clamp(local);
	}

	public static double seaFog(double oceanShare, double heightAboveSea, double windKmh, double rain, double timeFactor) {
		double windFactor = windKmh < 8 ? windKmh / 8 : 1 - clamp((windKmh - 45) / 25);
		return 0.8 * oceanShare * clamp(1 - heightAboveSea / 30) * windFactor * (1 - Math.min(1, rain * 6)) * timeFactor;
	}

	public static double weather(Snapshot snap, double x, double z) {
		double rain = snap.precip(x, z);
		double drizzle = 0.5 * smooth(0.03, 0.12, rain) * (1 - smooth(0.3, 0.55, rain));
		double front = 0;
		for (int i = 0; i < snap.systems.size(); i++) {
			PressureSystem p = snap.systems.get(i);
			double s = Math.min(1, p.s()) * p.envelope();
			if (!p.low || s <= 0) {
				continue;
			}
			double dx = x - p.x, dz = z - p.z;
			if (dx * dx + dz * dz > p.length() * p.length() * 2) {
				continue;
			}
			for (Front f : snap.fronts.get(i)) {
				if (f.type() != Front.WARM) {
					continue;
				}
				double[] d = f.distance(x, z);
				boolean ahead = Snapshot.wrap(Math.atan2(dz, dx) - p.warm) < 0;
				double r = ahead ? 160 : 60;
				front = Math.max(front, 0.6 * s * Math.max(0, 1 - d[1] * d[1]) * Math.exp(-d[0] * d[0] / (r * r)));
			}
		}
		return 1 - (1 - drizzle) * (1 - front);
	}

	private static double oceanUpwind(ServerLevel level, double x, double z, double[] wind, double speed) {
		if (speed < 1) {
			return 0;
		}
		int ocean = 0;
		for (int d : SEA_STEPS) {
			BlockPos pos = BlockPos.containing(x - wind[0] / speed * d, level.getSeaLevel(), z - wind[1] / speed * d);
			if (level.getBiome(pos).is(BiomeTags.IS_OCEAN)) {
				ocean++;
			}
		}
		return (double) ocean / SEA_STEPS.length;
	}

	private static double valley(ServerLevel level, int x, int z, int here) {
		double sum = 0;
		int n = 0;
		for (int i = 0; i < 8; i++) {
			int h = ground(level, x + (int) Math.round(Math.cos(i * Math.PI / 4) * VALLEY_RING), z + (int) Math.round(Math.sin(i * Math.PI / 4) * VALLEY_RING));
			if (h != Integer.MIN_VALUE) {
				sum += h;
				n++;
			}
		}
		return n < 5 ? 0 : clamp((sum / n - here) / VALLEY_DEPTH);
	}

	private static double water(ServerLevel level, int x, int z, int here) {
		int wet = isWater(level, x, z, here) ? 4 : 0, n = 1;
		for (int ring : new int[]{WATER_RING_NEAR, WATER_RING_FAR}) {
			for (int i = 0; i < 8; i++) {
				int sx = x + (int) Math.round(Math.cos(i * Math.PI / 4) * ring), sz = z + (int) Math.round(Math.sin(i * Math.PI / 4) * ring);
				wet += isWater(level, sx, sz, ground(level, sx, sz)) ? 1 : 0;
				n++;
			}
		}
		return clamp(2.5 * wet / n);
	}

	private static boolean isWater(ServerLevel level, int x, int z, int ground) {
		return ground != Integer.MIN_VALUE && level.getFluidState(new BlockPos(x, ground - 1, z)).is(FluidTags.WATER);
	}

	private static int ground(ServerLevel level, int x, int z) {
		return level.hasChunkAt(new BlockPos(x, level.getSeaLevel(), z)) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) : Integer.MIN_VALUE;
	}

	private static double clamp(double v) {
		return Math.max(0, Math.min(1, v));
	}

	private static double smooth(double a, double b, double v) {
		double t = clamp((v - a) / (b - a));
		return t * t * (3 - 2 * t);
	}
}

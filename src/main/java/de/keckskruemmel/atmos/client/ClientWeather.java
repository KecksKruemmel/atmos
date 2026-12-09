package de.keckskruemmel.atmos.client;

import java.util.List;

import de.keckskruemmel.atmos.net.CloudPayload;
import de.keckskruemmel.atmos.net.WeatherSyncPayload;

public final class ClientWeather {
	public static boolean active;
	public static float windX, windZ;
	public static float hail;
	public static float fog;
	public static List<WeatherSyncPayload.TornadoInfo> tornados = List.of();
	public static int sinceSync;
	private static float targetRain, rain, prevRain, targetThunder, thunder, prevThunder;
	public static CloudPayload clouds, oldClouds;
	public static int sinceClouds;
	public static double driftX, driftZ;
	private static final int CLOUD_BLEND = 100;
	private static final double KMH_TO_BLOCKS_PER_TICK = 1 / 72.0;

	private ClientWeather() {
	}

	static void accept(WeatherSyncPayload p) {
		if (!overworld()) {
			return;
		}
		active = true;
		de.keckskruemmel.atmos.sim.Season.clientYear = p.year();
		targetRain = p.precip() < 0.04f ? 0 : Math.min(1, p.precip() * 2.2f);
		targetThunder = p.thunder();
		windX = p.windX();
		windZ = p.windZ();
		hail = p.hail();
		fog = p.fog();
		AtmosFog.set(AtmosFog.WEATHER, AtmosFog.visibility(fog));
		tornados = p.tornados();
		sinceSync = 0;
	}

	static void acceptClouds(CloudPayload p) {
		oldClouds = clouds == null ? p : clouds;
		clouds = p;
		sinceClouds = 0;
	}

	static boolean overworld() {
		var level = net.minecraft.client.Minecraft.getInstance().level;
		return level != null && level.dimension() == net.minecraft.world.level.Level.OVERWORLD;
	}

	static void tick() {
		if (active && !overworld()) {
			reset();
			return;
		}
		sinceSync++;
		sinceClouds++;
		driftX += windX * KMH_TO_BLOCKS_PER_TICK;
		driftZ += windZ * KMH_TO_BLOCKS_PER_TICK;
		prevRain = rain;
		prevThunder = thunder;
		rain += (targetRain - rain) * 0.04f;
		thunder += (targetThunder - thunder) * 0.04f;
		AtmosFog.tick();
	}

	static void reset() {
		active = false;
		de.keckskruemmel.atmos.sim.Season.clientYear = -1;
		hail = fog = 0;
		AtmosFog.reset();
		HailClient.reset();
		WindSound.reset();
		RainClient.reset();
		StormClient.reset();
		tornados = List.of();
		clouds = oldClouds = null;
		targetRain = rain = prevRain = targetThunder = thunder = prevThunder = 0;
	}

	public static double x(WeatherSyncPayload.TornadoInfo t, float partial) {
		return t.x() + t.vx() * Math.min(40, sinceSync + partial);
	}

	public static double z(WeatherSyncPayload.TornadoInfo t, float partial) {
		return t.z() + t.vz() * Math.min(40, sinceSync + partial);
	}

	public static double cover(int layer, double x, double z) {
		if (clouds == null) {
			return 0;
		}
		double t = Math.min(1, sinceClouds / (double) CLOUD_BLEND);
		double now = sample(clouds, layer, x, z);
		return t >= 1 ? now : sample(oldClouds, layer, x, z) * (1 - t) + now * t;
	}

	private static double sample(CloudPayload p, int layer, double x, double z) {
		byte[] grid = layer == 0 ? p.deck() : p.heaps();
		int n = CloudPayload.SIZE;
		double gx = x / CloudPayload.CELL - p.x0() - 0.5, gz = z / CloudPayload.CELL - p.z0() - 0.5;
		int i = (int) Math.floor(gx), j = (int) Math.floor(gz);
		double fx = gx - i, fz = gz - j;
		double a = at(grid, i, j, n), b = at(grid, i + 1, j, n), c = at(grid, i, j + 1, n), d = at(grid, i + 1, j + 1, n);
		return ((a * (1 - fx) + b * fx) * (1 - fz) + (c * (1 - fx) + d * fx) * fz) / 255.0;
	}

	private static double at(byte[] grid, int i, int j, int n) {
		i = Math.max(0, Math.min(n - 1, i));
		j = Math.max(0, Math.min(n - 1, j));
		return grid[j * n + i] & 0xFF;
	}

	public static float rain(float partial) {
		return prevRain + (rain - prevRain) * partial;
	}

	public static float thunder(float partial) {
		return prevThunder + (thunder - prevThunder) * partial;
	}
}

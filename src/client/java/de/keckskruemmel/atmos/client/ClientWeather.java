package de.keckskruemmel.atmos.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import de.keckskruemmel.atmos.net.CloudPayload;
import de.keckskruemmel.atmos.net.WeatherSyncPayload;

public final class ClientWeather {
	public static boolean active;
	public static float windX, windZ;
	public static float hail;
	public static float fog;
	public static List<WeatherSyncPayload.TornadoInfo> tornados = List.of();
	public static int sinceSync;
	private static int clock;
	private static float targetWindX, targetWindZ, prevWindX, prevWindZ;
	private static final Map<Long, Track> CELLS = new HashMap<>();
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
		if (p.precip() < 0) {
			if (active) {
				reset();
			}
			return;
		}
		if (!active) {
			windX = prevWindX = p.windX();
			windZ = prevWindZ = p.windZ();
		}
		active = true;
		de.keckskruemmel.atmos.sim.Season.clientYear = p.year();
		targetRain = p.precip() < 0.04f ? 0 : Math.min(1, p.precip() * 2.2f);
		targetThunder = p.thunder();
		targetWindX = p.windX();
		targetWindZ = p.windZ();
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
		clock++;
		prevWindX = windX;
		prevWindZ = windZ;
		if (active) {
			windX += (targetWindX - windX) * 0.05f;
			windZ += (targetWindZ - windZ) * 0.05f;
		}
		var mc = net.minecraft.client.Minecraft.getInstance();
		TornadoTrack.tick(mc.level, tornados, sinceSync, mc.player.getY() - 2);
		if (clouds != null) {
			tickCells();
		}
		driftX += windX * KMH_TO_BLOCKS_PER_TICK;
		driftZ += windZ * KMH_TO_BLOCKS_PER_TICK;
		prevRain = rain;
		prevThunder = thunder;
		rain += (targetRain - rain) * 0.04f;
		thunder += (targetThunder - thunder) * 0.04f;
		AtmosFog.tick();
	}

	private static void tickCells() {
		CELLS.keySet().removeIf(id -> clouds.storms().stream().noneMatch(s -> s.id() == id));
		for (CloudPayload.Storm s : clouds.storms()) {
			double x = s.x() + s.vx() * sinceClouds, z = s.z() + s.vz() * sinceClouds;
			Track t = CELLS.get(s.id());
			if (t == null) {
				CELLS.put(s.id(), new Track(x, z, s.radius(), s.intensity()));
			} else {
				t.move(x, z, s.vx(), s.vz());
				t.ease(0.04, s.radius(), s.intensity());
			}
		}
	}

	static Track cell(long id) {
		return CELLS.get(id);
	}

	/** Seconds of storm animation. Unlike the world time it is never corrected by the server. */
	static double seconds(float partial) {
		return (clock + partial) / 20.0;
	}

	static double windAngle(float partial) {
		return Math.atan2(prevWindZ + (windZ - prevWindZ) * partial, prevWindX + (windX - prevWindX) * partial);
	}

	static void reset() {
		active = false;
		TornadoTrack.clear();
		CELLS.clear();
		clock = 0;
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
		TornadoTrack o = TornadoTrack.of(t.id());
		return o == null ? t.x() : o.track.x(partial);
	}

	public static double z(WeatherSyncPayload.TornadoInfo t, float partial) {
		TornadoTrack o = TornadoTrack.of(t.id());
		return o == null ? t.z() : o.track.z(partial);
	}

	public static double ground(WeatherSyncPayload.TornadoInfo t, float partial) {
		TornadoTrack o = TornadoTrack.of(t.id());
		return o == null ? 0 : o.track.get(TornadoTrack.GROUND, partial);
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

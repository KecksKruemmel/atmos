package de.keckskruemmel.atmos.sim;

import java.util.ArrayList;
import java.util.List;

import de.keckskruemmel.atmos.net.RadarPayload;
import de.keckskruemmel.atmos.net.StormPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

public final class Storms {
	static final double DISSIPATED = 60;
	static final double LAND_DECAY = 0.996, COOL_DECAY = 0.999, WARM_GAIN = 0.012, OLD_DECAY = 0.992;
	static final int BIRTHPLACES = 16;
	static final int SYNC_RANGE = 2400;

	private Storms() {
	}

	public static void tick(WeatherState st, ServerLevel level, long now, RandomSource rnd) {
		if (st.nextHurricane == 0) {
			st.nextHurricane = now + 24000 + rnd.nextInt(48000);
		}
		st.hurricanes.removeIf(h -> {
			h.x += h.vx;
			h.z += h.vz;
			h.age++;
			if (now % 20 == 0) {
				Holder<Biome> b = biome(level, h.x, h.z);
				if (h.age >= h.life) {
					h.wind *= OLD_DECAY;
				}
				if (!b.is(BiomeTags.IS_OCEAN)) {
					h.wind *= LAND_DECAY;
				} else if (warmSea(b) && h.age < h.life) {
					h.wind += (h.potential - h.wind) * WARM_GAIN;
				} else {
					h.wind *= COOL_DECAY;
				}
			}
			return h.wind < DISSIPATED || st.far(h.x, h.z, 8000);
		});
		st.blizzards.removeIf(b -> {
			b.x += b.vx;
			b.z += b.vz;
			b.age++;
			return b.age >= b.life || st.far(b.x, b.z, 6000);
		});
		if (now % 100 == 0) {
			spawn(st, level, now, rnd);
		}
	}

	private static Holder<Biome> biome(ServerLevel level, double x, double z) {
		return level.getBiome(BlockPos.containing(x, level.getSeaLevel(), z));
	}

	static boolean warmSea(Holder<Biome> b) {
		return b.is(Biomes.WARM_OCEAN) || b.is(Biomes.LUKEWARM_OCEAN) || b.is(Biomes.DEEP_LUKEWARM_OCEAN);
	}

	private static void spawn(WeatherState st, ServerLevel level, long now, RandomSource rnd) {
		double[] at = st.anchors.isEmpty() ? new double[2] : st.anchors.get(rnd.nextInt(st.anchors.size()));
		boolean due = st.on(Setting.HURRICANES) && now >= st.nextHurricane
				&& st.hurricanes.stream().noneMatch(h -> Math.hypot(h.x - at[0], h.z - at[1]) < WeatherState.REGION);
		if (due && !hurricaneSeason(rnd)) {
			st.nextHurricane = now + 12000;
		} else if (due) {
			double a = 0, x = 0, z = 0;
			boolean found = false;
			for (int i = 0; i < BIRTHPLACES && !found; i++) {
				a = rnd.nextDouble() * Math.PI * 2;
				double d = 1500 + rnd.nextDouble() * 1000;
				x = at[0] + Math.cos(a) * d;
				z = at[1] + Math.sin(a) * d;
				found = warmSea(biome(level, x, z));
			}
			if (found) {
				double heading = a + Math.PI + (rnd.nextDouble() - 0.5) * 0.7, speed = 0.12 + rnd.nextDouble() * 0.1;
				spawnHurricane(st, x, z, Math.cos(heading) * speed, Math.sin(heading) * speed, Hurricane.TYPICAL[0],
						125 + 150 * Math.pow(rnd.nextDouble(), 1.5), rnd);
				st.nextHurricane = now + (72000 + rnd.nextInt(72000)) / st.regions;
			} else {
				st.nextHurricane = now + 6000;
			}
		}
		if (!st.on(Setting.BLIZZARD) || st.blizzards.size() >= 2 * st.regions) {
			return;
		}
		for (PressureSystem p : st.systems) {
			double winter = Season.serverYear < 0 ? 0.5 : Math.max(0, -Season.warmth(Season.serverYear));
			if (!p.low || p.s() < 0.9 || p.envelope() < 0.5 || rnd.nextDouble() > 0.04 * winter) {
				continue;
			}
			double a = p.cold + 0.6, d = 0.45 * p.length();
			double x = p.x + Math.cos(a) * d, z = p.z + Math.sin(a) * d;
			if (Season.temperature(biome(level, x, z).value()) < 0.3f && !near(st, x, z, 1500)) {
				spawnBlizzard(st, x, z, p.vx, p.vz, 450 + rnd.nextDouble() * 250, 0.8 + 0.2 * rnd.nextDouble(), 8000 + rnd.nextInt(6000), rnd);
			}
		}
	}

	private static boolean hurricaneSeason(RandomSource rnd) {
		float y = Season.serverYear;
		return y < 0 || (y > 0.4f && y < 0.65f) || rnd.nextDouble() < 0.1;
	}

	private static boolean near(WeatherState st, double x, double z, double r) {
		for (Blizzard b : st.blizzards) {
			if (Math.hypot(b.x - x, b.z - z) < r) {
				return true;
			}
		}
		return false;
	}

	public static Hurricane spawnHurricane(WeatherState st, double x, double z, double vx, double vz, double wind, double potential, RandomSource rnd) {
		Hurricane h = new Hurricane();
		h.id = st.id();
		h.x = x;
		h.z = z;
		h.vx = vx;
		h.vz = vz;
		h.wind = wind;
		h.potential = Math.max(wind, potential);
		h.eye = 32 + 14 * rnd.nextDouble();
		h.life = 36000 + rnd.nextInt(12000);
		st.hurricanes.add(h);
		return h;
	}

	public static Blizzard spawnBlizzard(WeatherState st, double x, double z, double vx, double vz, double radius, double peak, long life, RandomSource rnd) {
		Blizzard b = new Blizzard();
		b.id = st.id();
		b.x = x;
		b.z = z;
		b.vx = vx;
		b.vz = vz;
		b.radius = radius;
		b.peak = peak;
		b.life = life;
		st.blizzards.add(b);
		return b;
	}

	public static double[] offshore(ServerLevel level, double px, double pz) {
		double[] best = null;
		int bestCount = 0;
		for (int i = 0; i < 16; i++) {
			double a = i * Math.PI / 8;
			int count = 0;
			double[] far = null;
			for (int d = 100; d <= 1000; d += 50) {
				double x = px + Math.cos(a) * d, z = pz + Math.sin(a) * d;
				if (biome(level, x, z).is(BiomeTags.IS_OCEAN)) {
					count++;
					far = new double[]{x, z};
				}
			}
			if (count > bestCount) {
				bestCount = count;
				best = far;
			}
		}
		return best;
	}

	public static StormPayload payload(WeatherState st, double x, double z) {
		List<StormPayload.HurricaneInfo> hs = new ArrayList<>();
		List<StormPayload.BlizzardInfo> bs = new ArrayList<>();
		if (st.on(Setting.HURRICANES)) {
			for (Hurricane h : st.hurricanes) {
				if (Math.hypot(h.x - x, h.z - z) < SYNC_RANGE) {
					hs.add(new StormPayload.HurricaneInfo(h.id, (float) h.x, (float) h.z, (float) h.vx, (float) h.vz, (float) h.wind, (float) h.eye));
				}
			}
		}
		if (st.on(Setting.BLIZZARD)) {
			for (Blizzard b : st.blizzards) {
				if (Math.hypot(b.x - x, b.z - z) < SYNC_RANGE) {
					bs.add(new StormPayload.BlizzardInfo(b.id, (float) b.x, (float) b.z, (float) b.vx, (float) b.vz, (float) b.radius, (float) b.intensity()));
				}
			}
		}
		return new StormPayload(st.get(Setting.BLIZZARD), st.on(Setting.HURRICANE_WIND), hs, bs);
	}

	public static void markers(Snapshot snap, List<RadarPayload.Marker> markers) {
		for (Hurricane h : snap.hurricanes) {
			int c = h.category();
			markers.add(new RadarPayload.Marker(RadarPayload.HURRICANE, (int) h.x, (int) h.z, (float) (h.vx * 1200), (float) (h.vz * 1200),
					c == 0 ? Component.translatable("atmos.radar.tropical_storm") : Component.translatable("atmos.radar.hurricane", c)));
		}
	}

	static String minutes(double ticks) {
		return String.valueOf(Math.max(1, Math.round(ticks / 1200)));
	}

	public static Component name(Hurricane h) {
		int c = h.category();
		return c == 0 ? Component.translatable("atmos.hurricane.tropical_storm") : Component.translatable("atmos.hurricane.name", c);
	}

	public static boolean warnings(Snapshot snap, double x, double z, int span, List<RadarPayload.Line> lines) {
		boolean warned = false;
		for (Hurricane h : snap.hurricanes) {
			double dx = h.x - x, dz = h.z - z, d = Math.sqrt(dx * dx + dz * dz);
			if (d > span + Hurricane.RADIUS) {
				continue;
			}
			warned = true;
			int c = h.category();
			lines.add(new RadarPayload.Line(c == 0 ? 0xFFFFA040 : 0xFFFF5050, c == 0
					? Component.translatable("atmos.radar.tropical_storm_warning", String.format("%.0f", d), WeatherManager.compass(dx, dz), WeatherManager.compass(h.vx, h.vz))
					: Component.translatable("atmos.radar.hurricane_warning", c, String.format("%.0f", d), WeatherManager.compass(dx, dz),
							WeatherManager.compass(h.vx, h.vz), String.format("%.0f", h.wind))));
			double eta = h.arrival(x, z);
			if (eta >= 0) {
				lines.add(new RadarPayload.Line(0xFFFFA040, Component.translatable("atmos.radar.hurricane_eta", minutes(eta))));
			}
		}
		for (Blizzard b : snap.blizzards) {
			double dx = b.x - x, dz = b.z - z, d = Math.sqrt(dx * dx + dz * dz);
			if (b.intensity() > 0.2 && d < span + b.radius) {
				warned = true;
				lines.add(new RadarPayload.Line(0xFFA0D0FF, Component.translatable("atmos.radar.blizzard_warning", String.format("%.0f", d), WeatherManager.compass(dx, dz))));
			}
		}
		return warned;
	}
}

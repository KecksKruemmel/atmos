package de.keckskruemmel.atmos.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import de.keckskruemmel.atmos.net.WeatherSyncPayload;
import de.keckskruemmel.atmos.sim.Tornado;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;

/** What a tornado looks like right now. Every value eases towards the last server update. */
final class TornadoTrack {
	static final int GROUND = 0, WIDTH = 1, BASE = 2, TOP = 3, EXPONENT = 4, SWAY = 5, ROPE = 6, GAP = 7, EF = 8, RED = 9, GREEN = 10, BLUE = 11;
	private static final double RATE = 0.08;
	private static final Map<Long, TornadoTrack> ALL = new HashMap<>();
	final Track track;
	int peak;
	private double turn, prevTurn;

	private TornadoTrack(Track track) {
		this.track = track;
	}

	static TornadoTrack of(long id) {
		return ALL.get(id);
	}

	static void clear() {
		ALL.clear();
	}

	static void tick(ClientLevel level, List<WeatherSyncPayload.TornadoInfo> tornados, int sinceSync, double fallbackY) {
		ALL.keySet().removeIf(id -> tornados.stream().noneMatch(t -> t.id() == id));
		for (WeatherSyncPayload.TornadoInfo t : tornados) {
			int ahead = Math.min(40, sinceSync);
			double x = t.x() + t.vx() * ahead, z = t.z() + t.vz() * ahead;
			TornadoTrack o = ALL.get(t.id());
			if (o == null) {
				o = new TornadoTrack(new Track(x, z, look(level, t, x, z, fallbackY)));
				ALL.put(t.id(), o);
			} else {
				o.track.move(x, z, sinceSync < 40 ? t.vx() : 0, sinceSync < 40 ? t.vz() : 0);
				o.track.ease(RATE, look(level, t, o.track.x(1), o.track.z(1), fallbackY));
			}
			o.peak = Math.max(o.peak, t.ef());
			o.prevTurn = o.turn;
			o.turn += (1.5 + o.track.get(EF, 1) * 0.45) / 20;
		}
	}

	double turn(float partial) {
		return prevTurn + (turn - prevTurn) * partial;
	}

	private static double[] look(ClientLevel level, WeatherSyncPayload.TornadoInfo t, double x, double z, double fallbackY) {
		int ef = Math.max(0, Math.min(5, t.ef()));
		double width = Math.max(2, t.width()), strength = t.width() / Tornado.WIDTH[ef];
		boolean rope = ef <= 1 || strength < 0.6;
		double base, top, exponent, sway;
		if (rope) {
			base = width * 0.45;
			top = width * 1.6;
			exponent = 3.0;
			sway = width / Math.max(0.5, strength);
		} else if (ef >= 4) {
			base = width * 0.9;
			top = width * 1.6;
			exponent = 1.3;
			sway = width * 0.2;
		} else {
			base = width * 0.35;
			top = width * 1.8;
			exponent = 2.2;
			sway = width * 0.6;
		}
		int variant = (int) Math.floorMod((t.id() * 2654435761L) >>> 16, 3L);
		double gap = (ef <= 2 ? 1 : 0.3) * new double[]{0, 0.12, 0.3}[variant] + (strength < 0.6 ? 0.15 : 0);
		double ground = ground(level, x, z, width * 0.5, fallbackY);
		BlockPos below = BlockPos.containing(x, height(level, x, z) - 1, z);
		int rgb = TornadoRenderer.mix(level.getBlockState(below).getMapColor(level, below).col, 0x8A6448, 0.75);
		return new double[]{ground, width, base, top, exponent, sway, rope ? 1 : 0, gap, ef, rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF};
	}

	private static double ground(ClientLevel level, double x, double z, double spread, double fallbackY) {
		double sum = 0;
		int n = 0;
		for (int i = 0; i < 5; i++) {
			int h = height(level, x + (i == 1 ? spread : i == 2 ? -spread : 0), z + (i == 3 ? spread : i == 4 ? -spread : 0));
			if (h > level.getMinBuildHeight()) {
				sum += h;
				n++;
			}
		}
		return n == 0 ? fallbackY : sum / n;
	}

	private static int height(ClientLevel level, double x, double z) {
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
	}
}

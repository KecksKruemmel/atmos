package de.keckskruemmel.atmos.client;

import java.util.List;

import com.mojang.blaze3d.vertex.VertexConsumer;
import de.keckskruemmel.atmos.sim.Hurricane;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import static de.keckskruemmel.atmos.client.TornadoRenderer.argb;
import static de.keckskruemmel.atmos.client.TornadoRenderer.billboard;
import static de.keckskruemmel.atmos.client.TornadoRenderer.hash;
import static de.keckskruemmel.atmos.client.TornadoRenderer.mix;
import static de.keckskruemmel.atmos.client.TornadoRenderer.smooth;

public final class HurricaneRenderer {
	private static final double DECK_Y = 166, WALL_BASE = 160, TOP = 300, CIRRUS_Y = 345, BAND_Y = 188, SHIELD = 5.6, MAX_DISTANCE = 1600;
	private static final double TURN = 6000, WALL_TURN = 1600;
	private static final int SECTORS = 48, SHIELD_SECTORS = 96, BAND_PUFFS = 64, WALL_PUFFS = 150, FLASHES = 5;
	private static final RenderType DECK = TornadoRenderer.BASE;
	private static final RenderType PUFF = TornadoRenderer.type("cumulus_puff", false);
	private static final RenderType RAIN = TornadoRenderer.type("rain_curtain", true);
	private static final double[] CURTAINS = {1.15, 1.8, 3};
	private static final RenderType CIRRUS = TornadoRenderer.type("cirrus", true);

	private HurricaneRenderer() {
	}

	public static void draw(Matrix4f pose, MultiBufferSource consumers, Vec3 cam) {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		List<Hurricane> all = StormClient.hurricanes(partial);
		if (level == null || all.isEmpty()) {
			return;
		}
		List<Hurricane> hs = all.stream().filter(h -> Math.hypot(h.x - cam.x, h.z - cam.z) < MAX_DISTANCE).toList();
		double tick = level.getGameTime() + partial;
		TornadoRenderer.pass(consumers, CIRRUS, buf -> hs.forEach(h -> cirrus(pose, buf, cam, h, tick)));
		TornadoRenderer.pass(consumers, DECK, buf -> hs.forEach(h -> {
			base(pose, buf, cam, h, tick);
			canopy(pose, buf, cam, h, tick);
			wall(pose, buf, cam, h, tick);
		}));
		if (cam.y < DECK_Y) {
			double sea = level.getSeaLevel();
			TornadoRenderer.pass(consumers, RAIN, buf -> hs.forEach(h -> curtains(pose, buf, cam, h, tick, sea)));
		}
		TornadoRenderer.pass(consumers, PUFF, buf -> hs.forEach(h -> {
			wallPuffs(pose, buf, cam, h, tick);
			bands(pose, buf, cam, h, tick);
		}));
	}

	private static double wallRadius(Hurricane h, double f) {
		return h.eye * (0.95 + 0.5 * f);
	}

	/** Height of the cloud shield: flat top around the eye, sloping down to the rain bands. */
	private static double shieldY(Hurricane h, double r) {
		double m = h.rmw(), lip = wallRadius(h, 1);
		double f = smooth((r - 1.9 * m) / ((SHIELD - 1.9) * m));
		return TOP + 7 * smooth((r - lip) / 18) - (TOP - BAND_Y + 4) * f;
	}

	/** 1 on a spiral arm, 0 between two arms. Turns with the rain bands. */
	private static double arm(Hurricane h, double a, double r, double tick) {
		double s = a - h.bandAngle(0, Math.max(r, 1), tick);
		return 0.5 + 0.34 * Math.cos(2 * s) + 0.16 * Math.cos(5 * s + 1.3);
	}

	/** How much of the inside of the eye can be seen: from within it or from high above. */
	private static double insight(Hurricane h, Vec3 cam) {
		double d = Math.hypot(h.x - cam.x, h.z - cam.z);
		return Math.max(1 - smooth((d - h.eye * 1.25) / (h.eye * 0.5)), smooth((cam.y - TOP) / 50));
	}

	private static void base(Matrix4f pose, VertexConsumer buf, Vec3 cam, Hurricane h, double tick) {
		int rings = 28, sectors = 64, cols = sectors + 1;
		double r0 = h.eye * 0.7, r1 = 0.62 * Hurricane.RADIUS;
		double dark = cam.y > DECK_Y ? 0 : 1;
		float[] px = new float[(rings + 1) * cols], py = new float[px.length], pz = new float[px.length], pu = new float[px.length], pv = new float[px.length];
		int[] color = new int[px.length];
		for (int k = 0; k <= rings; k++) {
			double r = r0 * Math.pow(r1 / r0, (double) k / rings);
			double edge = 1 - smooth((r - 0.8 * r1) / (0.2 * r1));
			for (int j = 0; j < cols; j++) {
				double a = j * Math.PI * 2 / sectors, x = h.x + Math.cos(a) * r, z = h.z + Math.sin(a) * r;
				double c = h.cover(x, z, tick) / Math.max(0.05, h.presence());
				int i = k * cols + j;
				px[i] = (float) (x - cam.x);
				py[i] = (float) (DECK_Y - 10 * c - cam.y);
				pz[i] = (float) (z - cam.z);
				pu[i] = (float) ((x - ClientWeather.driftX) / 180);
				pv[i] = (float) ((z - ClientWeather.driftZ) / 180);
				color[i] = argb(0.97 * smooth((c - 0.1) / 0.45) * edge * h.presence(), mix(mix(0xD9DDE3, 0x5C6169, dark * Math.pow(c, 1.4)), 0xE6EBFF, 0.75 * flash(h, x, z, tick)));
			}
		}
		TornadoRenderer.grid(pose, buf, px, py, pz, pu, pv, color, rings, cols);
	}

	private static void canopy(Matrix4f pose, VertexConsumer buf, Vec3 cam, Hurricane h, double tick) {
		int rings = 30, cols = SHIELD_SECTORS + 1;
		double m = h.rmw(), r0 = Math.max(2, wallRadius(h, 1) * (cam.y < DECK_Y ? insight(h, cam) : 1)), r1 = m * SHIELD, show = h.presence();
		boolean below = cam.y < DECK_Y;
		float[] px = new float[(rings + 1) * cols], py = new float[px.length], pz = new float[px.length], pu = new float[px.length], pv = new float[px.length];
		int[] color = new int[px.length];
		for (int k = 0; k <= rings; k++) {
			double r = r0 + (r1 - r0) * Math.pow((double) k / rings, 1.25), out = smooth((r - 1.4 * m) / (2 * m));
			for (int j = 0; j < cols; j++) {
				double a = j * Math.PI * 2 / SHIELD_SECTORS, arm = arm(h, a, r, tick);
				double edge = 1 - smooth((r - ((below ? 0.4 : 0.55) + 0.25 * arm) * r1) / ((below ? 0.35 : 0.2) * r1));
				double swirl = a - h.bandAngle(0, r, tick);
				int i = k * cols + j;
				px[i] = (float) (h.x + Math.cos(a) * r - cam.x);
				py[i] = (float) (shieldY(h, r) + 9 * out * (arm - 0.5) - cam.y);
				pz[i] = (float) (h.z + Math.sin(a) * r - cam.z);
				pu[i] = (float) (Math.cos(swirl) * r / 150);
				pv[i] = (float) (Math.sin(swirl) * r / 150);
				color[i] = argb(0.97 * edge * show, mix(below ? 0xA6ACB6 : 0xFFFFFF, below ? 0x686E78 : 0xA9B1BE, out * (1 - arm) * 0.95 + 0.12 * k / rings));
			}
		}
		TornadoRenderer.grid(pose, buf, px, py, pz, pu, pv, color, rings, cols);
	}

	private static void wall(Matrix4f pose, VertexConsumer buf, Vec3 cam, Hurricane h, double tick) {
		int rows = 10, cols = SECTORS + 1;
		double turn = tick * Math.PI * 2 / WALL_TURN, show = h.presence() * insight(h, cam);
		if (show < 0.03) {
			return;
		}
		float[] px = new float[(rows + 1) * cols], py = new float[px.length], pz = new float[px.length], pu = new float[px.length], pv = new float[px.length];
		int[] color = new int[px.length];
		for (int k = 0; k <= rows; k++) {
			double f = (double) k / rows, r = wallRadius(h, f), y = WALL_BASE + (TOP - WALL_BASE) * f;
			for (int j = 0; j < cols; j++) {
				double a = j * Math.PI * 2 / SECTORS;
				int i = k * cols + j;
				px[i] = (float) (h.x + Math.cos(a) * r - cam.x);
				py[i] = (float) (y - cam.y);
				pz[i] = (float) (h.z + Math.sin(a) * r - cam.z);
				pu[i] = (float) ((a + turn) * r / 90);
				pv[i] = (float) (y / 70);
				color[i] = argb(0.96 * show, mix(0x7C8189, 0xF4F6F8, Math.pow(f, 0.7)));
			}
		}
		TornadoRenderer.grid(pose, buf, px, py, pz, pu, pv, color, rows, cols);
	}

	private static void wallPuffs(Matrix4f pose, VertexConsumer buf, Vec3 cam, Hurricane h, double tick) {
		double turn = -tick * Math.PI * 2 / WALL_TURN, show = h.presence() * insight(h, cam);
		if (show < 0.03) {
			return;
		}
		for (int k = 0; k < WALL_PUFFS; k++) {
			double f = hash(h.id, k, 1), a = hash(h.id, k, 2) * Math.PI * 2 + turn;
			double r = wallRadius(h, f) - 3, y = WALL_BASE + (TOP - WALL_BASE) * f;
			double size = 10 + 10 * hash(h.id, k, 3);
			billboard(pose, buf, cam, h.x + Math.cos(a) * r, y, h.z + Math.sin(a) * r, size, hash(h.id, k, 4) * 6,
					argb(0.9 * show, mix(0x868B93, 0xF6F7F9, Math.pow(f, 0.7))));
		}
	}

	private static void bands(Matrix4f pose, VertexConsumer buf, Vec3 cam, Hurricane h, double tick) {
		double m = h.rmw(), r0 = 1.7 * m, r1 = 0.55 * Hurricane.RADIUS, show = h.presence();
		boolean below = cam.y < DECK_Y;
		for (int arm = 0; arm < 2; arm++) {
			for (int j = 0; j < BAND_PUFFS; j++) {
				double r = r0 * Math.pow(r1 / r0, (j + hash(h.id, j, 10 + arm)) / BAND_PUFFS);
				double fade = smooth((r - 1.6 * m) / m) * (1 - smooth((r - 0.5 * Hurricane.RADIUS) / (0.4 * Hurricane.RADIUS)));
				if (fade * show < 0.05) {
					continue;
				}
				double a = h.bandAngle(arm, r, tick) + (hash(h.id, j, 20 + arm) - 0.5) * 0.12;
				double across = (hash(h.id, j, 30 + arm) - 0.5) * 18, x = h.x + Math.cos(a) * (r + across), z = h.z + Math.sin(a) * (r + across);
				double size = 16 + r * 0.035, top = 20 + 40 * fade * hash(h.id, j, 40 + arm), lift = Math.max(BAND_Y, shieldY(h, r) - 8);
				TornadoRenderer.billboard(pose, buf, cam, x, BAND_Y, z, size * 1.2, 0, argb(0.85 * fade * show, below ? 0x747A84 : 0x9095A0));
				if (below) {
					continue;
				}
				billboard(pose, buf, cam, x, lift + top * 0.6, z, size, hash(h.id, j, 50 + arm) * 6, argb(0.9 * fade * show, mix(0xB6BBC4, 0xFAFBFC, 0.6)));
			}
		}
	}

	/** Rain hanging under the eyewall and the bands, seen from the ground. */
	private static void curtains(Matrix4f pose, VertexConsumer buf, Vec3 cam, Hurricane h, double tick, double sea) {
		int rows = 4, cols = SHIELD_SECTORS + 1;
		double d = Math.hypot(h.x - cam.x, h.z - cam.z), turn = tick * Math.PI * 2 / WALL_TURN;
		for (double c : CURTAINS) {
			double r = h.rmw() * c, near = smooth((Math.abs(d - r) - 25) / 70);
			if (near <= 0) {
				continue;
			}
			float[] px = new float[(rows + 1) * cols], py = new float[px.length], pz = new float[px.length], pu = new float[px.length], pv = new float[px.length];
			int[] color = new int[px.length];
			for (int j = 0; j < cols; j++) {
				double a = j * Math.PI * 2 / SHIELD_SECTORS, x = h.x + Math.cos(a) * r, z = h.z + Math.sin(a) * r;
				double wet = smooth(h.precip(x, z, tick) / 0.9), around = Math.round(r / 20) / (Math.PI * 2);
				for (int k = 0; k <= rows; k++) {
					double f = (double) k / rows, y = sea - 4 + (DECK_Y - sea) * f;
					int i = k * cols + j;
					px[i] = (float) (x - cam.x);
					py[i] = (float) (y - cam.y);
					pz[i] = (float) (z - cam.z);
					pu[i] = (float) ((a + turn) * around);
					pv[i] = (float) (-f * 2 - tick / 30);
					color[i] = argb(0.75 * wet * near * (0.45 + 0.55 * f) * smooth(f * 5), mix(0x8A919C, 0x626872, f));
				}
			}
			TornadoRenderer.grid(pose, buf, px, py, pz, pu, pv, color, rows, cols);
		}
	}

	/** Lightning glowing inside the cloud deck, mostly in the eyewall and the rain bands. */
	private static double flash(Hurricane h, double x, double z, double tick) {
		double glow = 0;
		for (int i = 0; i < FLASHES; i++) {
			double period = 90 + 70 * hash(h.id, i, 60), cycle = tick / period + hash(h.id, i, 61), age = TornadoRenderer.frac(cycle) * period;
			if (age > 9) {
				continue;
			}
			int n = (int) (Math.floor(cycle) % 4096);
			double r = h.rmw() * (0.9 + 3 * hash(h.id + i, n, 62) * hash(h.id + i, n, 63)), a = hash(h.id + i, n, 64) * Math.PI * 2;
			double dx = h.x + Math.cos(a) * r - x, dz = h.z + Math.sin(a) * r - z;
			double flicker = age < 3 ? 1 : age < 5 ? 0.35 : 0.8 * (1 - (age - 5) / 4);
			glow = Math.max(glow, flicker * Math.exp(-(dx * dx + dz * dz) / (70 * 70)));
		}
		return glow;
	}

	private static void cirrus(Matrix4f pose, VertexConsumer buf, Vec3 cam, Hurricane h, double tick) {
		int rings = 12, cols = SECTORS + 1;
		double r0 = 2.2 * h.rmw(), r1 = 0.95 * Hurricane.RADIUS, turn = tick * Math.PI * 2 / (TURN * 2);
		float[] px = new float[(rings + 1) * cols], py = new float[px.length], pz = new float[px.length], pu = new float[px.length], pv = new float[px.length];
		int[] color = new int[px.length];
		for (int k = 0; k <= rings; k++) {
			double r = r0 + (r1 - r0) * k / rings;
			double alpha = h.presence() * 0.55 * smooth((r - r0) / (1.5 * h.rmw())) * (1 - smooth((r - 0.6 * Hurricane.RADIUS) / (0.35 * Hurricane.RADIUS)));
			for (int j = 0; j < cols; j++) {
				double a = j * Math.PI * 2 / SECTORS;
				int i = k * cols + j;
				px[i] = (float) (h.x + Math.cos(a) * r - cam.x);
				py[i] = (float) (CIRRUS_Y - cam.y);
				pz[i] = (float) (h.z + Math.sin(a) * r - cam.z);
				pu[i] = (float) ((double) j / SECTORS * 12 - turn);
				pv[i] = (float) ((r - tick * 0.15) / 220);
				color[i] = argb(alpha, 0xFFFFFF);
			}
		}
		TornadoRenderer.grid(pose, buf, px, py, pz, pu, pv, color, rings, cols);
	}
}

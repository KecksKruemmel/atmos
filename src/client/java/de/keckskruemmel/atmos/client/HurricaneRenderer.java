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
	private static final double DECK_Y = 166, WALL_BASE = 160, TOP = 300, CIRRUS_Y = 345, BAND_Y = 188, MAX_DISTANCE = 1600;
	private static final double TURN = 6000, WALL_TURN = 1600;
	private static final int SECTORS = 48, BAND_PUFFS = 46, WALL_PUFFS = 96;
	private static final RenderType DECK = TornadoRenderer.BASE;
	private static final RenderType PUFF = TornadoRenderer.type("cumulus_puff", false);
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
		TornadoRenderer.pass(consumers, PUFF, buf -> hs.forEach(h -> {
			wallPuffs(pose, buf, cam, h, tick);
			bands(pose, buf, cam, h, tick);
		}));
	}

	private static double wallRadius(Hurricane h, double f) {
		return h.eye * (0.95 + 0.5 * f);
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
				double c = h.cover(x, z, tick);
				int i = k * cols + j;
				px[i] = (float) (x - cam.x);
				py[i] = (float) (DECK_Y - 10 * c - cam.y);
				pz[i] = (float) (z - cam.z);
				pu[i] = (float) ((x - ClientWeather.driftX) / 180);
				pv[i] = (float) ((z - ClientWeather.driftZ) / 180);
				color[i] = argb(0.97 * smooth((c - 0.1) / 0.45) * edge, mix(0xD9DDE3, 0x5C6169, dark * Math.pow(c, 1.4)));
			}
		}
		TornadoRenderer.grid(pose, buf, px, py, pz, pu, pv, color, rings, cols);
	}

	private static void canopy(Matrix4f pose, VertexConsumer buf, Vec3 cam, Hurricane h, double tick) {
		int rings = 14, cols = SECTORS + 1;
		double r0 = wallRadius(h, 1), r1 = h.rmw() * 4, turn = tick * Math.PI * 2 / TURN;
		float[] px = new float[(rings + 1) * cols], py = new float[px.length], pz = new float[px.length], pu = new float[px.length], pv = new float[px.length];
		int[] color = new int[px.length];
		for (int k = 0; k <= rings; k++) {
			double r = r0 + (r1 - r0) * Math.pow((double) k / rings, 1.3);
			double alpha = 0.97 * (1 - smooth((r - 0.7 * r1) / (0.3 * r1)));
			for (int j = 0; j < cols; j++) {
				double a = j * Math.PI * 2 / SECTORS;
				int i = k * cols + j;
				px[i] = (float) (h.x + Math.cos(a) * r - cam.x);
				py[i] = (float) (TOP + 14 * (1 - (r / r1) * (r / r1)) - cam.y);
				pz[i] = (float) (h.z + Math.sin(a) * r - cam.z);
				pu[i] = (float) (Math.cos(a + turn) * r / 170);
				pv[i] = (float) (Math.sin(a + turn) * r / 170);
				color[i] = argb(alpha, mix(0xFFFFFF, 0xD8DDE4, 0.3 * k / rings));
			}
		}
		TornadoRenderer.grid(pose, buf, px, py, pz, pu, pv, color, rings, cols);
	}

	private static void wall(Matrix4f pose, VertexConsumer buf, Vec3 cam, Hurricane h, double tick) {
		int rows = 10, cols = SECTORS + 1;
		double turn = tick * Math.PI * 2 / WALL_TURN;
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
				color[i] = argb(0.96, mix(0x7C8189, 0xF4F6F8, Math.pow(f, 0.7)));
			}
		}
		TornadoRenderer.grid(pose, buf, px, py, pz, pu, pv, color, rows, cols);
	}

	private static void wallPuffs(Matrix4f pose, VertexConsumer buf, Vec3 cam, Hurricane h, double tick) {
		double turn = -tick * Math.PI * 2 / WALL_TURN;
		for (int k = 0; k < WALL_PUFFS; k++) {
			double f = hash(h.id, k, 1), a = hash(h.id, k, 2) * Math.PI * 2 + turn;
			double r = wallRadius(h, f) - 3, y = WALL_BASE + (TOP - WALL_BASE) * f;
			double size = 10 + 10 * hash(h.id, k, 3);
			billboard(pose, buf, cam, h.x + Math.cos(a) * r, y, h.z + Math.sin(a) * r, size, hash(h.id, k, 4) * 6,
					argb(0.9, mix(0x868B93, 0xF6F7F9, Math.pow(f, 0.7))));
		}
	}

	private static void bands(Matrix4f pose, VertexConsumer buf, Vec3 cam, Hurricane h, double tick) {
		double m = h.rmw(), r0 = 1.7 * m, r1 = 0.55 * Hurricane.RADIUS;
		for (int arm = 0; arm < 2; arm++) {
			for (int j = 0; j < BAND_PUFFS; j++) {
				double r = r0 * Math.pow(r1 / r0, (j + hash(h.id, j, 10 + arm)) / BAND_PUFFS);
				double fade = smooth((r - 1.6 * m) / m) * (1 - smooth((r - 0.5 * Hurricane.RADIUS) / (0.4 * Hurricane.RADIUS)));
				if (fade < 0.05) {
					continue;
				}
				double a = h.bandAngle(arm, r, tick) + (hash(h.id, j, 20 + arm) - 0.5) * 0.12;
				double across = (hash(h.id, j, 30 + arm) - 0.5) * 18, x = h.x + Math.cos(a) * (r + across), z = h.z + Math.sin(a) * (r + across);
				double size = 16 + r * 0.035, top = 20 + 40 * fade * hash(h.id, j, 40 + arm);
				TornadoRenderer.billboard(pose, buf, cam, x, BAND_Y, z, size * 1.2, 0, argb(0.85 * fade, 0x9095A0));
				billboard(pose, buf, cam, x, BAND_Y + top, z, size, hash(h.id, j, 50 + arm) * 6, argb(0.9 * fade, mix(0xB6BBC4, 0xFAFBFC, 0.6)));
			}
		}
	}

	private static void cirrus(Matrix4f pose, VertexConsumer buf, Vec3 cam, Hurricane h, double tick) {
		int rings = 12, cols = SECTORS + 1;
		double r0 = 2.2 * h.rmw(), r1 = 0.95 * Hurricane.RADIUS, turn = tick * Math.PI * 2 / (TURN * 2);
		float[] px = new float[(rings + 1) * cols], py = new float[px.length], pz = new float[px.length], pu = new float[px.length], pv = new float[px.length];
		int[] color = new int[px.length];
		for (int k = 0; k <= rings; k++) {
			double r = r0 + (r1 - r0) * k / rings;
			double alpha = 0.55 * smooth((r - r0) / (1.5 * h.rmw())) * (1 - smooth((r - 0.6 * Hurricane.RADIUS) / (0.35 * Hurricane.RADIUS)));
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

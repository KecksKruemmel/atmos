package de.keckskruemmel.atmos.client;

import de.keckskruemmel.atmos.net.CloudPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import static de.keckskruemmel.atmos.client.TornadoRenderer.argb;
import static de.keckskruemmel.atmos.client.TornadoRenderer.billboard;
import static de.keckskruemmel.atmos.client.TornadoRenderer.hash;
import static de.keckskruemmel.atmos.client.TornadoRenderer.mix;
import static de.keckskruemmel.atmos.client.TornadoRenderer.scale;
import static de.keckskruemmel.atmos.client.TornadoRenderer.smooth;
import static de.keckskruemmel.atmos.client.TornadoRenderer.vertex;

public final class CloudRenderer {
	private static final double CUMULUS_BASE = 192, DECK_BASE = 168, STORM_BASE = 178, RANGE = 720, CU_CELL = 96;
	private static final int DECK_GRID = 48;
	private static final RenderType PUFF = TornadoRenderer.type("cumulus_puff", false);
	private static final RenderType CIRRUS = TornadoRenderer.type("cirrus", true);
	private static final double CIRRUS_BASE = 310;
	private static final int HAZE = 0xC6D4E6;
	private static double warm, sunX;

	private CloudRenderer() {
	}

	public static boolean active() {
		return ClientWeather.clouds != null;
	}

	public static void draw(Matrix4f pose, MultiBufferSource consumers, Vec3 cam) {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null || !active()) {
			return;
		}
		float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		double time = ClientWeather.seconds(partial);
		TornadoRenderer.light(level, partial);
		double a = (((level.getDayTime() % 24000) / 24000.0 - 0.25 + 1) % 1) * Math.PI * 2;
		sunX = -Math.sin(a);
		warm = Math.cos(a) > -0.2 ? smooth(1 - Math.abs(Math.cos(a)) / 0.3) : 0;
		TornadoRenderer.pass(consumers, CIRRUS, buf -> cirrus(pose, buf, cam));
		TornadoRenderer.pass(consumers, TornadoRenderer.BASE, buf -> deck(pose, buf, cam));
		TornadoRenderer.pass(consumers, PUFF, buf -> {
			cumulus(pose, buf, cam);
			storms(pose, buf, cam, time, partial);
		});
	}

	private static int tint(int rgb, double sunSide, double dist) {
		return mix(mix(rgb, 0xFFB27A, warm * (0.25 + 0.3 * Math.max(0, sunSide))), HAZE, 0.6 * smooth(dist / RANGE));
	}

	private static void cirrus(Matrix4f pose, VertexConsumer buf, Vec3 cam) {
		int n = 24, cols = n + 1;
		double range = RANGE * 1.3, step = range * 2 / n;
		double ox = Math.floor(cam.x / step) * step - range, oz = Math.floor(cam.z / step) * step - range;
		float[] px = new float[cols * cols], py = new float[cols * cols], pz = new float[cols * cols], pu = new float[cols * cols], pv = new float[cols * cols];
		int[] color = new int[cols * cols];
		for (int k = 0; k <= n; k++) {
			for (int j = 0; j <= n; j++) {
				double x = ox + j * step, z = oz + k * step, dist = Math.hypot(x - cam.x, z - cam.z);
				double c = ClientWeather.cover(0, x, z);
				double veil = smooth(c * 5) * (1 - smooth((c - 0.45) / 0.3));
				double alpha = (0.18 + 0.55 * veil) * (1 - smooth((dist - range * 0.75) / (range * 0.25)));
				int i = k * cols + j;
				px[i] = (float) (x - cam.x);
				py[i] = (float) (CIRRUS_BASE - cam.y);
				pz[i] = (float) (z - cam.z);
				pu[i] = (float) ((x - ClientWeather.driftX * 1.8) / 420);
				pv[i] = (float) ((z - ClientWeather.driftZ * 1.8) / 420);
				color[i] = argb(alpha, tint(0xFFFFFF, (x - cam.x) / (dist + 1) * sunX, dist * 0.6));
			}
		}
		TornadoRenderer.grid(pose, buf, px, py, pz, pu, pv, color, n, cols);
	}

	private static double edge(double dist) {
		return 1 - smooth((dist - RANGE * 0.7) / (RANGE * 0.3));
	}

	private static void deck(Matrix4f pose, VertexConsumer buf, Vec3 cam) {
		int n = DECK_GRID, cols = n + 1;
		double step = RANGE * 2 / n;
		double ox = Math.floor(cam.x / step) * step - RANGE, oz = Math.floor(cam.z / step) * step - RANGE;
		for (int layer = 0; layer < 2; layer++) {
			float[] px = new float[cols * cols], py = new float[cols * cols], pz = new float[cols * cols], pu = new float[cols * cols], pv = new float[cols * cols];
			int[] color = new int[cols * cols];
			boolean any = false;
			for (int k = 0; k <= n; k++) {
				for (int j = 0; j <= n; j++) {
					double x = ox + j * step, z = oz + k * step;
					double c = ClientWeather.cover(0, x, z);
					double dist = Math.hypot(x - cam.x, z - cam.z);
					double alpha = smooth((c - 0.12) / 0.45) * (layer == 0 ? 0.97 : 0.75) * edge(dist);
					int rgb = layer == 0 ? mix(0xE6E9EE, 0x666A72, Math.pow(c, 1.4)) : mix(0xF2F4F7, 0x9DA1A9, c);
					int i = k * cols + j;
					px[i] = (float) (x - cam.x);
					py[i] = (float) (DECK_BASE + layer * 16 - c * 12 * (1 - layer) - cam.y);
					pz[i] = (float) (z - cam.z);
					pu[i] = (float) ((x - ClientWeather.driftX) / 180);
					pv[i] = (float) ((z - ClientWeather.driftZ) / 180 + layer * 0.37);
					color[i] = argb(alpha, tint(rgb, (x - cam.x) / (dist + 1) * sunX, dist));
					any |= alpha > 0.01;
				}
			}
			if (any) {
				TornadoRenderer.grid(pose, buf, px, py, pz, pu, pv, color, n, cols);
			}
		}
	}

	private static void cumulus(Matrix4f pose, VertexConsumer buf, Vec3 cam) {
		double dx = ClientWeather.driftX, dz = ClientWeather.driftZ;
		int i0 = (int) Math.floor((cam.x - dx - RANGE) / CU_CELL), i1 = (int) Math.floor((cam.x - dx + RANGE) / CU_CELL);
		int j0 = (int) Math.floor((cam.z - dz - RANGE) / CU_CELL), j1 = (int) Math.floor((cam.z - dz + RANGE) / CU_CELL);
		for (int i = i0; i <= i1; i++) {
			for (int j = j0; j <= j1; j++) {
				long id = i * 73856093L ^ j * 19349663L;
				double x = (i + 0.15 + 0.7 * hash(id, 0, 1)) * CU_CELL + dx, z = (j + 0.15 + 0.7 * hash(id, 0, 2)) * CU_CELL + dz;
				double dist = Math.hypot(x - cam.x, z - cam.z);
				if (dist > RANGE) {
					continue;
				}
				double cover = ClientWeather.cover(1, x, z) * (1 - ClientWeather.cover(0, x, z));
				double grow = smooth((cover * 1.5 - hash(id, 0, 3)) / 0.12);
				if (grow < 0.02) {
					continue;
				}
				double r = (18 + 32 * hash(id, 0, 4)) * (0.7 + 0.8 * cover) * (0.4 + 0.6 * grow);
				double tall = r * (0.6 + 1.8 * cover * cover);
				cloud(pose, buf, cam, x, CUMULUS_BASE + 10 * hash(id, 0, 5), z, r, tall, grow * edge(dist), id, dist);
			}
		}
	}

	private static void cloud(Matrix4f pose, VertexConsumer buf, Vec3 cam, double x, double base, double z, double r, double tall, double alpha, long id, double dist) {
		flat(pose, buf, cam, x, base, z, r * 0.95, argb(alpha * 0.9, tint(0xAEB3BC, 0, dist)));
		int n = 14 + (int) (r / 2.5);
		for (int k = 0; k < n; k++) {
			double a = hash(id, k, 6) * Math.PI * 2, rr = r * Math.sqrt(hash(id, k, 7)) * 0.8;
			double hf = Math.pow(1 - rr / r, 0.8) * (0.25 + 0.75 * hash(id, k, 8));
			double size = r * (0.22 + 0.18 * hash(id, k, 9)) * (1 - 0.3 * hf) + 3;
			int rgb = scale(mix(0xB4B9C2, 0xFFFFFF, 0.3 + 0.7 * hf), 0.92 + 0.1 * Math.cos(a) * sunX);
			billboard(pose, buf, cam, x + Math.cos(a) * rr, base + 3 + hf * tall, z + Math.sin(a) * rr, size, 0,
					argb(alpha * 0.95, tint(rgb, Math.cos(a) * sunX, dist)));
		}
	}

	private static void storms(Matrix4f pose, VertexConsumer buf, Vec3 cam, double time, float partial) {
		double wind = ClientWeather.windAngle(partial);
		for (CloudPayload.Storm s : ClientWeather.clouds.storms()) {
			Track track = ClientWeather.cell(s.id());
			if (track == null) {
				continue;
			}
			double x = track.x(partial), z = track.z(partial), dist = Math.hypot(x - cam.x, z - cam.z) * 0.7;
			double in = Math.min(1, track.get(1, partial));
			double r = track.get(0, partial) * 0.5 + 25, top = STORM_BASE + 70 + 150 * in;
			double baseY = STORM_BASE - (s.supercell() ? 10 : 0);
			flat(pose, buf, cam, x, baseY, z, r * 1.5, argb(0.95 * in + 0.05, tint(0x474A51, 0, dist)));
			double count = 50 + in * 80;
			for (int k = 0; k < count; k++) {
				double hf = TornadoRenderer.frac((k + 0.5) * 0.618034);
				double a = hash(s.id(), k, 1) * Math.PI * 2 + (s.supercell() ? time * 0.04 * (1 - hf) : 0);
				double rr = r * (0.6 + 0.3 * Math.sin(hf * Math.PI)) * Math.sqrt(hash(s.id(), k, 2));
				double y = baseY + 6 + hf * (top - baseY) + 2 * Math.sin(time * 0.15 + k);
				double size = r * (0.5 + 0.25 * hash(s.id(), k, 3));
				int rgb = mix(0x5E6269, 0xFAFBFC, Math.pow(hf, 0.5));
				billboard(pose, buf, cam, x + Math.cos(a) * rr, y, z + Math.sin(a) * rr, size, 0, argb(0.92 * Math.min(1, count - k), tint(rgb, Math.cos(a) * sunX, dist)));
			}
			double ax = x + Math.cos(wind) * r * 1.6, az = z + Math.sin(wind) * r * 1.6;
			for (int k = 0; k < 26; k++) {
				double along = (hash(s.id(), k, 4) - 0.3) * r * 3.6, across = (hash(s.id(), k, 5) - 0.5) * r * 2.2 * (1 + along / (r * 4));
				double px = ax + Math.cos(wind) * along - Math.sin(wind) * across, pz = az + Math.sin(wind) * along + Math.cos(wind) * across;
				double y = top - 8 + 10 * hash(s.id(), k, 6);
				flat(pose, buf, cam, px, y, pz, r * 0.9, argb(0.8 * in, tint(0xC9CDD4, 0, dist)));
				billboard(pose, buf, cam, px, y + 3, pz, r * 0.5, 0, argb(0.7 * in, tint(0xEEF0F3, Math.cos(wind) * sunX, dist)));
			}
		}
	}

	private static void flat(Matrix4f pose, VertexConsumer buf, Vec3 cam, double x, double y, double z, double half, int color) {
		float ox = (float) (x - cam.x), oy = (float) (y - cam.y), oz = (float) (z - cam.z), h = (float) half;
		vertex(buf, pose, ox - h, oy, oz - h, 0, 0, color);
		vertex(buf, pose, ox + h, oy, oz - h, 1, 0, color);
		vertex(buf, pose, ox + h, oy, oz + h, 1, 1, color);
		vertex(buf, pose, ox - h, oy, oz + h, 0, 1, color);
	}
}

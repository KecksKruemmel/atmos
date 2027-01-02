package de.keckskruemmel.atmos.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import de.keckskruemmel.atmos.Atmos;
import de.keckskruemmel.atmos.mixin.client.ClientLevelAccessor;
import de.keckskruemmel.atmos.mixin.client.RenderTypeAccessor;
import de.keckskruemmel.atmos.net.WeatherSyncPayload;
import de.keckskruemmel.atmos.sim.Noise;
import de.keckskruemmel.atmos.sim.Tornado;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class TornadoRenderer {
	private static final int RINGS = 40, SEGMENTS = 36;
	private static final double MAX_DISTANCE = 900;
	static final RenderPipeline PIPELINE = RenderPipeline.builder()
			.withLocation(Identifier.fromNamespaceAndPath(Atmos.MOD_ID, "pipeline/storm"))
			.withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
			.withUniform("Projection", UniformType.UNIFORM_BUFFER)
			.withVertexShader("core/position_tex_color")
			.withFragmentShader("core/position_tex_color")
			.withSampler("Sampler0")
			.withBlend(BlendFunction.TRANSLUCENT)
			.withCull(false)
			.withDepthWrite(false)
			.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
			.withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
			.build();
	private static final RenderType FUNNEL = type("tornado_funnel", true);
	private static final RenderType PUFF = type("cloud_puff", false);
	private static final RenderType RAIN = type("rain_curtain", true);
	static final RenderType BASE = type("cloud_base", true);
	private static double ambient = 1, visibility = 2500;
	static double reach = Double.POSITIVE_INFINITY;

	private record Shell(double scale, double alpha, double spin, double lumps, int seed) {
	}

	private static final Shell CORE = new Shell(0.78, 0.97, 1.5, 0.08, 11);
	private static final Shell SHEATH = new Shell(1.12, 0.5, 0.8, 0.2, 23);

	private TornadoRenderer() {
	}

	static RenderType type(String name, boolean repeat) {
		Identifier tex = Identifier.fromNamespaceAndPath(Atmos.MOD_ID, "textures/environment/" + name + ".png");
		RenderSetup setup = RenderSetup.builder(PIPELINE)
				.withTexture("Sampler0", tex, () -> repeat ? RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR)
						: RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
				.sortOnUpload()
				.createRenderSetup();
		return RenderTypeAccessor.atmos$create(Atmos.MOD_ID + "_" + name, setup);
	}

	public static boolean anythingToDraw() {
		return !ClientWeather.tornados.isEmpty();
	}

	private static final class Shape {
		double cx, cz, ground, height, width, base, top, exponent, sway, time, gap;
		double vx, vz, light, sunX, sunWeight, ef, rope, turn, texture;
		int peak, groundRgb;
		long id;

		double radius(double f) {
			return base + (top - base) * Math.pow(f, exponent);
		}

		double offsetX(double f) {
			double s = Math.sin(Math.PI * f) * sway;
			return s * Math.sin(time * 0.35 + f * 2.4) + rope * 0.45 * s * Math.sin(time * 0.8 + f * 7.5);
		}

		double offsetZ(double f) {
			double s = Math.sin(Math.PI * f) * sway;
			return s * Math.cos(time * 0.27 + f * 1.9) + rope * 0.45 * s * Math.cos(time * 0.7 + f * 6.8);
		}

		double cloudBase() {
			return ground + height;
		}
	}

	public static void draw(Matrix4f pose, MultiBufferSource consumers, Vec3 camera) {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null) {
			return;
		}
		float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		double time = ClientWeather.seconds(partial);
		light(level, partial);
		List<Shape> shapes = new ArrayList<>();
		for (WeatherSyncPayload.TornadoInfo t : ClientWeather.tornados) {
			TornadoTrack track = TornadoTrack.of(t.id());
			if (track == null) {
				continue;
			}
			double x = track.track.x(partial), z = track.track.z(partial);
			double dx = x - camera.x, dz = z - camera.z;
			if (dx * dx + dz * dz > MAX_DISTANCE * MAX_DISTANCE) {
				continue;
			}
			shapes.add(shape(level, t, track, x, z, time, partial, camera));
		}
		pass(consumers, BASE, buf -> shapes.forEach(s -> stormBase(pose, buf, camera, s)));
		pass(consumers, RAIN, buf -> shapes.forEach(s -> rainCurtains(pose, buf, camera, s)));
		pass(consumers, FUNNEL, buf -> shapes.forEach(s -> {
			shell(pose, buf, camera, s, CORE);
			shell(pose, buf, camera, s, SHEATH);
			double vortices = Math.min(1, s.ef - 3) * (1 - s.rope);
			if (vortices > 0.01) {
				subVortices(pose, buf, camera, s, vortices);
			}
		}));
		pass(consumers, PUFF, buf -> shapes.forEach(s -> {
			funnelPuffs(pose, buf, camera, s);
			wallCloud(pose, buf, camera, s);
			debrisCloud(pose, buf, camera, s);
		}));
	}

	static void light(ClientLevel level, float partial) {
		ambient = Math.max(0.1, 1 - level.getSkyDarken() / 13.0);
		if (((ClientLevelAccessor) level).atmos$getSkyFlashTime() > 0) {
			ambient = Math.max(ambient, 1.15);
		}
		visibility = 2500 * (1 - 0.8 * level.getRainLevel(partial)) * (1 - 0.55 * StormClient.murk);
	}

	static void pass(MultiBufferSource consumers, RenderType type, Consumer<VertexConsumer> body) {
		body.accept(consumers.getBuffer(type));
		if (consumers instanceof MultiBufferSource.BufferSource source) {
			source.endBatch(type);
		}
	}

	private static Shape shape(ClientLevel level, WeatherSyncPayload.TornadoInfo t, TornadoTrack track, double x, double z, double time, float partial, Vec3 cam) {
		Shape s = new Shape();
		Track v = track.track;
		s.cx = x;
		s.cz = z;
		s.ground = v.get(TornadoTrack.GROUND, partial);
		s.height = Math.max(s.ground + 70, 192) - s.ground;
		s.width = v.get(TornadoTrack.WIDTH, partial);
		s.base = v.get(TornadoTrack.BASE, partial);
		s.top = v.get(TornadoTrack.TOP, partial);
		s.exponent = v.get(TornadoTrack.EXPONENT, partial);
		s.sway = v.get(TornadoTrack.SWAY, partial);
		s.rope = v.get(TornadoTrack.ROPE, partial);
		s.gap = v.get(TornadoTrack.GAP, partial);
		s.ef = v.get(TornadoTrack.EF, partial);
		s.groundRgb = clamp(v.get(TornadoTrack.RED, partial)) << 16 | clamp(v.get(TornadoTrack.GREEN, partial)) << 8 | clamp(v.get(TornadoTrack.BLUE, partial));
		s.peak = track.peak;
		s.turn = track.turn(partial);
		s.texture = Tornado.WIDTH[Math.max(0, Math.min(5, track.peak))] * (track.peak >= 4 ? 1.18 : 0.65);
		s.id = t.id();
		s.time = time;
		s.vx = t.vx();
		s.vz = t.vz();
		lighting(level, s, cam);
		return s;
	}

	private static void lighting(ClientLevel level, Shape s, Vec3 cam) {
		double tod = ((level.getDayTime() % 24000) / 24000.0 - 0.25 + 1) % 1;
		double a = tod * Math.PI * 2;
		s.sunX = -Math.sin(a);
		s.sunWeight = Math.max(0, Math.min(1, Math.cos(a) * 3 + 0.4)) * (1 - 0.5 * Math.abs(Math.cos(a)));
		double tx = cam.x - s.cx, tz = cam.z - s.cz, len = Math.hypot(tx, tz) + 1e-6;
		double front = s.sunX * tx / len;
		s.light = 0.78 + 0.3 * front * s.sunWeight - 0.25 * Math.max(0, -front) * s.sunWeight;
	}

	private static void shell(Matrix4f pose, VertexConsumer buf, Vec3 cam, Shape s, Shell shell) {
		int cols = SEGMENTS + 1, n = (RINGS + 1) * cols;
		float[] px = new float[n], py = new float[n], pz = new float[n], pu = new float[n], pv = new float[n];
		int[] color = new int[n];
		double viewAngle = Math.atan2(cam.z - s.cz, cam.x - s.cx);
		double turn = s.turn * shell.spin, scroll = frac(s.time * 0.18);
		double uRepeat = Math.max(2, Math.round(s.texture * shell.scale / 6));
		for (int k = 0; k <= RINGS; k++) {
			double f = (double) k / RINGS;
			double cx = s.cx + s.offsetX(f), cz = s.cz + s.offsetZ(f), y = s.ground + f * s.height;
			double r0 = s.radius(f) * shell.scale;
			for (int j = 0; j <= SEGMENTS; j++) {
				double a = 2 * Math.PI * j / SEGMENTS;
				double swirl = a / (2 * Math.PI) * 4 - turn * 0.25 + f * 3;
				double lump = Noise.value(swirl, f * 7 + s.time * 0.2, shell.seed) - 0.5;
				double r = r0 * (1 + shell.lumps * 2 * lump);
				int i = k * cols + j;
				px[i] = (float) (cx + Math.cos(a) * r - cam.x);
				py[i] = (float) (y + lump * shell.lumps * 6 - cam.y);
				pz[i] = (float) (cz + Math.sin(a) * r - cam.z);
				pu[i] = (float) ((double) j / SEGMENTS * uRepeat - frac(turn * 0.02 * uRepeat));
				pv[i] = (float) (f * s.height / 48 - scroll);
				color[i] = shade(s, shell, f, a, viewAngle, lump);
			}
		}
		grid(pose, buf, px, py, pz, pu, pv, color, RINGS, cols);
	}

	private static int shade(Shape s, Shell shell, double f, double a, double viewAngle, double lump) {
		double facing = Math.cos(a - viewAngle);
		double sun = Math.cos(a) * s.sunX;
		double light = s.light * (0.82 + 0.22 * sun * s.sunWeight) * (0.8 + 0.2 * f) * (1 + 0.55 * lump);
		double dirt = Math.max(0, 1 - f / 0.22);
		int rgb = scale(mix(0xA8AAB0, s.groundRgb, dirt * 0.8), light);
		// fade towards the outline, otherwise the funnel looks like a glass tube
		double rim = smooth(Math.abs(facing) / (shell == CORE ? 0.5 : 0.95));
		double edge = Math.min(1, (1 - f) / 0.08 + 0.3);
		double cond = s.gap <= 0 ? 1 : 0.1 + 0.9 * smooth((f - s.gap * 0.6) / (s.gap * 0.4));
		return argb(shell.alpha * rim * edge * cond, rgb);
	}

	private static void subVortices(Matrix4f pose, VertexConsumer buf, Vec3 cam, Shape s, double strength) {
		int n = s.peak >= 5 ? 4 : 3;
		for (int v = 0; v < n; v++) {
			Shape sub = new Shape();
			double phase = s.time * 1.1 + v * 2 * Math.PI / n;
			double orbit = s.base * 0.75;
			sub.cx = s.cx + Math.cos(phase) * orbit;
			sub.cz = s.cz + Math.sin(phase) * orbit;
			sub.ground = s.ground;
			sub.height = s.height * 0.4;
			sub.width = s.width * 0.22;
			sub.base = sub.width * 0.5;
			sub.top = sub.width * 1.6;
			sub.exponent = 2;
			sub.sway = sub.width;
			sub.ef = s.ef;
			sub.time = s.time + v;
			sub.rope = 1;
			sub.turn = s.turn + v;
			sub.texture = sub.width * 0.64;
			sub.light = s.light * 0.9;
			sub.sunX = s.sunX;
			sub.sunWeight = s.sunWeight;
			sub.groundRgb = s.groundRgb;
			shell(pose, buf, cam, sub, new Shell(1, 0.7 * strength, 2.2, 0.2, 51 + v));
		}
	}

	/** Shreds of cloud that climb and circle around the funnel and hide its smooth outline. */
	private static void funnelPuffs(Matrix4f pose, VertexConsumer buf, Vec3 cam, Shape s) {
		double viewAngle = Math.atan2(cam.z - s.cz, cam.x - s.cx);
		double big = Math.max(0, Math.min(1, s.ef - 3)) * (1 - s.rope), count = 220;
		for (int i = 0; i < count; i++) {
			double r1 = hash(s.id, i, 31), r2 = hash(s.id, i, 32), r3 = hash(s.id, i, 33), r4 = hash(s.id, i, 34);
			double f = frac(r1 + s.time * (0.012 + 0.014 * r2));
			double a = r3 * Math.PI * 2 + s.turn * (0.55 + 0.35 * r4);
			double front = smooth((Math.cos(a - viewAngle) + 0.35) / 0.6);
			double cond = s.gap <= 0 ? 1 : smooth((f - s.gap * 0.6) / (s.gap * 0.4));
			double alpha = (0.3 + 0.3 * big) * front * cond * Math.min(1, Math.min(f * 12, (1 - f) * 8)) * Math.min(1, count - i);
			if (alpha < 0.01) {
				continue;
			}
			double radius = s.radius(f), ring = radius * (0.5 + 0.32 * big + 0.2 * r2), size = radius * (0.62 - 0.32 * big + 0.28 * r4) + 0.6;
			double light = s.light * (0.8 + 0.24 * Math.cos(a) * s.sunX * s.sunWeight) * (0.84 + 0.3 * r2) * (0.82 + 0.18 * f);
			int rgb = scale(mix(0xA8AAB0, s.groundRgb, Math.max(0, 1 - f / 0.25) * 0.75), light);
			billboard(pose, buf, cam, s.cx + s.offsetX(f) + Math.cos(a) * ring, s.ground + f * s.height, s.cz + s.offsetZ(f) + Math.sin(a) * ring,
					size, r1 * 6.28 + s.turn * 0.1, argb(alpha, rgb));
		}
	}

	private static void debrisCloud(Matrix4f pose, VertexConsumer buf, Vec3 cam, Shape s) {
		double count = 28 + s.ef * 18;
		double h = 8 + s.ef * 5;
		double omega = 6 + s.ef * 4;
		int dark = mix(s.groundRgb, 0x3A3836, 0.45);
		for (int i = 0; i < count; i++) {
			double r1 = hash(s.id, i, 1), r2 = hash(s.id, i, 2), r3 = hash(s.id, i, 3), r4 = hash(s.id, i, 4), r5 = hash(s.id, i, 5);
			double life = 5 + r1 * 6, cycle = s.time / life + r2, p = frac(cycle);
			double start = (s.base * 0.7 + s.width * 0.45) * (0.45 + r4), radius = start * (0.8 + 0.9 * p);
			// distance turned since this puff appeared: fast close to the funnel, slower further out
			double turned = 2.037 * Math.log(1 + 1.125 * p) - 0.667 * p;
			double angle = r5 * Math.PI * 2 + Math.floor(cycle) * 2.4 + life * omega / Math.max(4, start) * turned;
			double x = s.cx + Math.cos(angle) * radius, z = s.cz + Math.sin(angle) * radius;
			double y = s.ground + p * h * (0.5 + r3) + 1;
			double size = (2.5 + s.width * 0.2) * (0.6 + 1.4 * p) * (0.7 + 0.6 * r3);
			double alpha = 0.8 * Math.pow(Math.sin(Math.PI * p), 0.6) * (0.55 + 0.45 * r1) * Math.min(1, count - i);
			billboard(pose, buf, cam, x, y, z, size, r2 * 6.28 + s.time * 0.3, argb(alpha, scale(dark, s.light * (0.85 + 0.3 * r4))));
		}
	}

	private static void wallCloud(Matrix4f pose, VertexConsumer buf, Vec3 cam, Shape s) {
		double top = s.radius(1);
		double cx = s.cx + s.offsetX(1), cz = s.cz + s.offsetZ(1), cy = s.cloudBase();
		for (int i = 0; i < 22; i++) {
			double r1 = hash(s.id, i, 11), r2 = hash(s.id, i, 12), r3 = hash(s.id, i, 13);
			double ring = top * (0.8 + r1 * 1.2) + 6;
			double angle = r2 * Math.PI * 2 + s.time * 0.08;
			double y = cy - 4 - r3 * 10 * (1.4 - r1);
			double size = top * (0.45 + 0.4 * r3) + 9;
			billboard(pose, buf, cam, cx + Math.cos(angle) * ring, y, cz + Math.sin(angle) * ring, size, r1 * 6.28,
					argb(0.9, scale(0x4C4E54, s.light * (0.8 + 0.3 * r3))));
		}
		for (int i = 0; i < 12; i++) {
			double r1 = hash(s.id, i, 21), r2 = hash(s.id, i, 22), r3 = hash(s.id, i, 23);
			double p = frac(s.time / 14 + r1);
			double ring = (top * 2.5 + 20) * (1 - p) + top * 0.6;
			double angle = r2 * Math.PI * 2 + s.time * 0.35 + p * 2;
			double y = cy - 14 - r3 * 8 + p * 10;
			double alpha = 0.7 * Math.sin(Math.PI * p);
			billboard(pose, buf, cam, cx + Math.cos(angle) * ring, y, cz + Math.sin(angle) * ring, 5 + r3 * 7, r3 * 6.28,
					argb(alpha, scale(0x6A6C72, s.light)));
		}
	}

	private static void stormBase(Matrix4f pose, VertexConsumer buf, Vec3 cam, Shape s) {
		int rings = 8, segs = 40, cols = segs + 1, n = (rings + 1) * cols;
		double radius = 280, cy = s.cloudBase() + 3;
		float[] px = new float[n], py = new float[n], pz = new float[n], pu = new float[n], pv = new float[n];
		int[] color = new int[n];
		for (int k = 0; k <= rings; k++) {
			double f = (double) k / rings;
			double r = radius * f * f + s.radius(1) * 0.5;
			for (int j = 0; j <= segs; j++) {
				double a = 2 * Math.PI * j / segs;
				double x = s.cx + Math.cos(a) * r, z = s.cz + Math.sin(a) * r;
				int i = k * cols + j;
				px[i] = (float) (x - cam.x);
				py[i] = (float) (cy + 6 * f - 3 * (1 - f) - cam.y);
				pz[i] = (float) (z - cam.z);
				pu[i] = (float) (x / 96 + frac(s.time / 48));
				pv[i] = (float) (z / 96);
				color[i] = argb(0.92 * Math.min(1, (1 - f) * 2.2), scale(0x56585E, s.light * 0.9));
			}
		}
		grid(pose, buf, px, py, pz, pu, pv, color, rings, cols);
	}

	private static void rainCurtains(Matrix4f pose, VertexConsumer buf, Vec3 cam, Shape s) {
		double rear = Math.abs(s.vx) + Math.abs(s.vz) < 1e-4 ? 0 : Math.atan2(-s.vz, -s.vx);
		for (int layer = 0; layer < 2; layer++) {
			int segs = 28, rows = 3, cols = segs + 1, n = (rows + 1) * cols;
			double radius = s.radius(1) * 1.4 + 30 + layer * 28;
			float[] px = new float[n], py = new float[n], pz = new float[n], pu = new float[n], pv = new float[n];
			int[] color = new int[n];
			for (int k = 0; k <= rows; k++) {
				double f = (double) k / rows;
				double y = s.ground - 2 + f * (s.height + 4);
				for (int j = 0; j <= segs; j++) {
					double t = (double) j / segs;
					double a = rear - 1.2 + t * 3.4 + layer * 0.4;
					double wobble = 1 + 0.12 * (Noise.value(t * 5 + layer * 3, s.time * 0.05, 61) - 0.5);
					int i = k * cols + j;
					px[i] = (float) (s.cx + Math.cos(a) * radius * wobble - cam.x);
					py[i] = (float) (y - cam.y);
					pz[i] = (float) (s.cz + Math.sin(a) * radius * wobble - cam.z);
					pu[i] = (float) (t * radius * 3.4 / 24);
					pv[i] = (float) (y / 40 + frac(s.time * 1.4));
					double fade = Math.pow(Math.sin(Math.PI * t), 1.5) * (k == rows ? 0.3 : k == 0 ? 0.6 : 1) * (layer == 0 ? 0.42 : 0.3);
					color[i] = argb(fade, scale(0x9A9FA8, s.light * 0.85));
				}
			}
			grid(pose, buf, px, py, pz, pu, pv, color, rows, cols);
		}
	}

	static void grid(Matrix4f pose, VertexConsumer buf, float[] px, float[] py, float[] pz, float[] pu, float[] pv, int[] color, int rows, int cols) {
		for (int k = 0; k < rows; k++) {
			for (int j = 0; j < cols - 1; j++) {
				int a = k * cols + j;
				for (int i : new int[]{a, a + 1, a + cols + 1, a + cols}) {
					vertex(buf, pose, px[i], py[i], pz[i], pu[i], pv[i], color[i]);
				}
			}
		}
	}

	static void billboard(Matrix4f pose, VertexConsumer buf, Vec3 cam, double x, double y, double z, double size, double rot, int color) {
		double dx = x - cam.x, dy = y - cam.y, dz = z - cam.z;
		double len = Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-6;
		dx /= len;
		dy /= len;
		dz /= len;
		double rx = -dz, rz = dx, rl = Math.hypot(rx, rz) + 1e-6;
		rx /= rl;
		rz /= rl;
		double ux = -rz * dy, uy = rz * dx - rx * dz, uz = rx * dy;
		double c = Math.cos(rot) * size, sn = Math.sin(rot) * size;
		double ax = rx * c + ux * sn, ay = uy * sn, az = rz * c + uz * sn;
		double bx = -rx * sn + ux * c, by = uy * c, bz = -rz * sn + uz * c;
		float ox = (float) (x - cam.x), oy = (float) (y - cam.y), oz = (float) (z - cam.z);
		vertex(buf, pose, (float) (ox - ax - bx), (float) (oy - ay - by), (float) (oz - az - bz), 0, 1, color);
		vertex(buf, pose, (float) (ox + ax - bx), (float) (oy + ay - by), (float) (oz + az - bz), 1, 1, color);
		vertex(buf, pose, (float) (ox + ax + bx), (float) (oy + ay + by), (float) (oz + az + bz), 1, 0, color);
		vertex(buf, pose, (float) (ox - ax + bx), (float) (oy - ay + by), (float) (oz - az + bz), 0, 0, color);
	}

	static void vertex(VertexConsumer buf, Matrix4f pose, float x, float y, float z, float u, float v, int argb) {
		double dist = Math.sqrt(x * x + y * y + z * z);
		double haze = Math.exp(-dist / visibility);
		float k = dist > reach ? (float) (reach / dist) : 1;
		double alpha = (argb >>> 24) * haze;
		if (reach < Double.POSITIVE_INFINITY) {
			alpha = Math.min(255, alpha * 2);
		}
		buf.addVertex(pose, x * k, y * k, z * k).setUv(u, v).setColor(clamp((argb >> 16 & 0xFF) * ambient), clamp((argb >> 8 & 0xFF) * ambient),
				clamp((argb & 0xFF) * ambient), (int) alpha);
	}

	static double hash(long id, int i, int salt) {
		long h = id * 0x9E3779B97F4A7C15L + i * 0xC2B2AE3D27D4EB4FL + salt * 0x165667B19E3779F9L;
		h ^= h >>> 33;
		h *= 0xFF51AFD7ED558CCDL;
		h ^= h >>> 33;
		return (h >>> 11) / (double) (1L << 53);
	}

	static double frac(double v) {
		return v - Math.floor(v);
	}

	static double smooth(double v) {
		v = Math.max(0, Math.min(1, v));
		return v * v * (3 - 2 * v);
	}

	static int mix(int a, int b, double t) {
		t = Math.max(0, Math.min(1, t));
		int r = (int) ((a >> 16 & 0xFF) * (1 - t) + (b >> 16 & 0xFF) * t);
		int g = (int) ((a >> 8 & 0xFF) * (1 - t) + (b >> 8 & 0xFF) * t);
		int bl = (int) ((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
		return r << 16 | g << 8 | bl;
	}

	static int scale(int rgb, double k) {
		return clamp((rgb >> 16 & 0xFF) * k) << 16 | clamp((rgb >> 8 & 0xFF) * k) << 8 | clamp((rgb & 0xFF) * k);
	}

	static int argb(double alpha, int rgb) {
		return (int) (Math.max(0, Math.min(1, alpha)) * 255) << 24 | rgb;
	}

	static int clamp(double v) {
		return (int) Math.max(0, Math.min(255, v));
	}
}

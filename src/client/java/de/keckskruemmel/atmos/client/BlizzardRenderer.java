package de.keckskruemmel.atmos.client;

import java.util.List;

import com.mojang.blaze3d.vertex.VertexConsumer;
import de.keckskruemmel.atmos.net.StormPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.WeatherRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class BlizzardRenderer {
	private static final Identifier SNOW = Identifier.withDefaultNamespace("textures/environment/snow.png");
	static final float TAKE_OVER = 0.15f;
	private static final double CURTAIN_BOTTOM = 40, CURTAIN_TOP = 160;
	private static final int SECTORS = 48;
	private static final RenderType CURTAIN = TornadoRenderer.type("rain_curtain", true);
	public static int quads;

	private BlizzardRenderer() {
	}

	public static void draw(MultiBufferSource buffers, Vec3 cam, WeatherRenderState state) {
		quads = 0;
		float b = StormClient.blizzard;
		if (b < TAKE_OVER || state.intensity < 0.04f) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		double speed = Math.hypot(ClientWeather.windX, ClientWeather.windZ) + 1e-3;
		float ux = (float) (ClientWeather.windX / speed), uz = (float) (ClientWeather.windZ / speed);
		float lean = (float) Math.min(1.6, speed / 55);
		float time = mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		float alpha = Math.min(1, (b - TAKE_OVER) / 0.3f);
		float maxDist2 = state.radius * state.radius;
		VertexConsumer vc = buffers.getBuffer(RenderTypes.weather(SNOW, Minecraft.useShaderTransparency()));
		for (List<WeatherEffectRenderer.ColumnInstance> list : List.of(state.rainColumns, state.snowColumns)) {
			for (WeatherEffectRenderer.ColumnInstance c : list) {
				float cx = (float) (c.x() + 0.5 - cam.x), cz = (float) (c.z() + 0.5 - cam.z);
				float dist2 = cx * cx + cz * cz, len = (float) Math.sqrt(dist2);
				float px = len < 0.3f ? 0.5f : -cz / len * 0.5f, pz = len < 0.3f ? 0 : cx / len * 0.5f;
				float yBottom = (float) (c.bottomY() - cam.y), yTop = (float) (c.topY() - cam.y), height = yTop - yBottom;
				float tx = -ux * lean * height, tz = -uz * lean * height;
				float side = (ux * px + uz * pz) * 2;
				float u0 = c.uOffset() - time * 0.06f * lean * side, v0 = c.vOffset() - time * 0.02f;
				float vBottom = v0 + height * 0.125f;
				int color = ARGB.white(alpha * (1 - 0.6f * Math.min(1, dist2 / maxDist2)));
				vc.addVertex(cx - px, yBottom, cz - pz).setUv(u0, vBottom).setColor(color).setLight(c.lightCoords());
				vc.addVertex(cx + px, yBottom, cz + pz).setUv(u0 + 1, vBottom).setColor(color).setLight(c.lightCoords());
				vc.addVertex(cx + px + tx, yTop, cz + pz + tz).setUv(u0 + 1, v0).setColor(color).setLight(c.lightCoords());
				vc.addVertex(cx - px + tx, yTop, cz - pz + tz).setUv(u0, v0).setColor(color).setLight(c.lightCoords());
				quads++;
			}
		}
		state.rainColumns.clear();
		state.snowColumns.clear();
	}

	public static void sky(Matrix4f pose, MultiBufferSource consumers, Vec3 cam) {
		List<StormPayload.BlizzardInfo> all = StormClient.blizzards();
		float outside = 1 - Math.min(1, StormClient.blizzard / 0.6f);
		if (all.isEmpty() || outside <= 0) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		double time = mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		double since = StormClient.since() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		TornadoRenderer.pass(consumers, CURTAIN, buf -> {
			for (StormPayload.BlizzardInfo b : all) {
				double x = b.x() + b.vx() * since, z = b.z() + b.vz() * since;
				for (double share : new double[]{0.62, 0.8}) {
					curtain(pose, buf, cam, x, z, b.radius() * share, b.strength() * outside * (share < 0.7 ? 0.5 : 0.4), time);
				}
			}
		});
	}

	private static void curtain(Matrix4f pose, VertexConsumer buf, Vec3 cam, double x, double z, double r, double alpha, double time) {
		int cols = SECTORS + 1;
		float[] px = new float[2 * cols], py = new float[px.length], pz = new float[px.length], pu = new float[px.length], pv = new float[px.length];
		int[] color = new int[px.length];
		double around = Math.round(r * Math.PI * 2 / 60);
		for (int k = 0; k < 2; k++) {
			double y = k == 0 ? CURTAIN_BOTTOM : CURTAIN_TOP;
			for (int j = 0; j < cols; j++) {
				double a = j * Math.PI * 2 / SECTORS;
				int i = k * cols + j;
				px[i] = (float) (x + Math.cos(a) * r - cam.x);
				py[i] = (float) (y - cam.y);
				pz[i] = (float) (z + Math.sin(a) * r - cam.z);
				pu[i] = (float) (around * j / SECTORS + time * 0.004);
				pv[i] = (float) (y / 90 - time * 0.01);
				color[i] = TornadoRenderer.argb(alpha * (k == 0 ? 1 : 0.35), 0xDCE1E8);
			}
		}
		TornadoRenderer.grid(pose, buf, px, py, pz, pu, pv, color, 1, cols);
	}
}

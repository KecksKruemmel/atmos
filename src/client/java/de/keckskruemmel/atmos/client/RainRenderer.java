package de.keckskruemmel.atmos.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import de.keckskruemmel.atmos.Atmos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.WeatherRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class RainRenderer {
	private static final Identifier TEXTURE = Atmos.id("textures/environment/rain_streaks.png");
	private static final float U_SPAN = 0.5f;
	public static int quads;

	private RainRenderer() {
	}

	public static boolean active() {
		Minecraft mc = Minecraft.getInstance();
		return ClientWeather.active && mc.level != null && mc.level.dimension() == Level.OVERWORLD;
	}

	public static void draw(MultiBufferSource buffers, Vec3 cam, WeatherRenderState state) {
		quads = 0;
		float rain = state.intensity;
		if (rain < 0.04f || state.rainColumns.isEmpty()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		double speed = Math.sqrt(ClientWeather.windX * ClientWeather.windX + ClientWeather.windZ * ClientWeather.windZ);
		float leanX = 0, leanZ = 0;
		if (speed > 1) {
			double lean = Math.min(speed > 88 ? 0.7 + Math.min(0.45, (speed - 88) / 250) : 0.7, 0.8 * speed / 100);
			leanX = (float) (-ClientWeather.windX / speed * lean);
			leanZ = (float) (-ClientWeather.windZ / speed * lean);
		}
		float density = Mth.clamp(0.15f + 0.85f * rain, 0, 1);
		float perBlock = Mth.lerp(rain, 0.42f, 0.2f), fall = Mth.lerp(rain, 0.3f, 0.55f);
		float alpha = Mth.lerp(rain, 0.5f, 1.0f) * Math.min(1, rain / 0.15f);
		float time = mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		int passes = rain > 0.55f ? 2 : 1;
		float maxDist2 = state.radius * state.radius;
		VertexConsumer vc = buffers.getBuffer(RenderTypes.weather(TEXTURE, Minecraft.useShaderTransparency()));
		for (WeatherEffectRenderer.ColumnInstance c : state.rainColumns) {
			if (hash(c.x(), c.z(), 0) >= density) {
				continue;
			}
			float cx = (float) (c.x() + 0.5 - cam.x), cz = (float) (c.z() + 0.5 - cam.z);
			float dist2 = cx * cx + cz * cz, len = Mth.sqrt(dist2);
			float px = len < 0.3f ? 0.5f : -cz / len * 0.5f, pz = len < 0.3f ? 0 : cx / len * 0.5f;
			float yBottom = (float) (c.bottomY() - cam.y), yTop = (float) (c.topY() - cam.y), height = yTop - yBottom;
			float tx = leanX * height, tz = leanZ * height;
			int color = ARGB.white(alpha * (1 - 0.5f * Math.min(1, dist2 / maxDist2)));
			for (int pass = 0; pass < passes; pass++) {
				float u0 = c.uOffset() + pass * 0.5f, v0 = hash(c.x(), c.z(), 1 + pass) - time * fall * perBlock;
				float vBottom = v0 + height * perBlock;
				vc.addVertex(cx - px, yBottom, cz - pz).setUv(u0, vBottom).setColor(color).setLight(c.lightCoords());
				vc.addVertex(cx + px, yBottom, cz + pz).setUv(u0 + U_SPAN, vBottom).setColor(color).setLight(c.lightCoords());
				vc.addVertex(cx + px + tx, yTop, cz + pz + tz).setUv(u0 + U_SPAN, v0).setColor(color).setLight(c.lightCoords());
				vc.addVertex(cx - px + tx, yTop, cz - pz + tz).setUv(u0, v0).setColor(color).setLight(c.lightCoords());
				quads++;
			}
		}
		state.rainColumns.clear();
	}

	private static float hash(int x, int z, int salt) {
		int h = x * 73856093 ^ z * 19349663 ^ salt * 83492791;
		h ^= h >>> 13;
		h *= 0x5bd1e995;
		h ^= h >>> 15;
		return (h & 0xFFFFFF) / (float) 0x1000000;
	}
}

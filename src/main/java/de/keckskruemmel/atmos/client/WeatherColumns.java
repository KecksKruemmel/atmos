package de.keckskruemmel.atmos.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Backport of the weather column extraction that newer versions do in WeatherEffectRenderer.
 * Holds the rain and snow columns around the camera for one frame.
 */
public final class WeatherColumns {
	private static final ResourceLocation SNOW = ResourceLocation.withDefaultNamespace("textures/environment/snow.png");

	public record ColumnInstance(int x, int z, int bottomY, int topY, float uOffset, float vOffset, int lightCoords) {
	}

	public final List<ColumnInstance> rainColumns = new ArrayList<>();
	public final List<ColumnInstance> snowColumns = new ArrayList<>();
	public float intensity;
	public int radius;

	public static WeatherColumns extract(Level level, int ticks, float partial, Vec3 cam) {
		WeatherColumns state = new WeatherColumns();
		float rain = level.getRainLevel(partial);
		if (rain <= 0) {
			return state;
		}
		int radius = Minecraft.useFancyGraphics() ? 10 : 5;
		int camX = Mth.floor(cam.x), camY = Mth.floor(cam.y), camZ = Mth.floor(cam.z);
		RandomSource random = RandomSource.create();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int z = camZ - radius; z <= camZ + radius; z++) {
			for (int x = camX - radius; x <= camX + radius; x++) {
				int height = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
				int bottom = Math.max(camY - radius, height), top = Math.max(camY + radius, height);
				if (top - bottom == 0) {
					continue;
				}
				pos.set(x, camY, z);
				Biome biome = level.getBiome(pos).value();
				if (!biome.hasPrecipitation()) {
					continue;
				}
				Biome.Precipitation precipitation = biome.getPrecipitationAt(pos);
				if (precipitation == Biome.Precipitation.NONE) {
					continue;
				}
				random.setSeed(x * x * 3121 + x * 45238971 ^ z * z * 418711 + z * 13761);
				pos.set(x, Math.max(camY, height), z);
				int light = LevelRenderer.getLightColor(level, pos);
				if (precipitation == Biome.Precipitation.RAIN) {
					state.rainColumns.add(rainColumn(random, ticks, x, bottom, top, z, light, partial));
				} else {
					state.snowColumns.add(snowColumn(random, ticks, x, bottom, top, z, light, partial));
				}
			}
		}
		state.intensity = rain;
		state.radius = radius;
		return state;
	}

	private static ColumnInstance rainColumn(RandomSource random, int ticks, int x, int bottom, int top, int z, int light, float partial) {
		int t = ticks & 131071;
		int seed = x * x * 3121 + x * 45238971 + z * z * 418711 + z * 13761 & 0xFF;
		float speed = 3 + random.nextFloat();
		float v = -((t + seed) + partial) / 32f * speed;
		return new ColumnInstance(x, z, bottom, top, 0, v % 32f, light);
	}

	private static ColumnInstance snowColumn(RandomSource random, int ticks, int x, int bottom, int top, int z, int light, float partial) {
		float time = ticks + partial;
		float u = (float) (random.nextDouble() + time * 0.01f * (float) random.nextGaussian());
		float drift = (float) (random.nextDouble() + time * (float) random.nextGaussian() * 0.001f);
		float fall = -((ticks & 511) + partial) / 512f;
		int packed = LightTexture.pack((LightTexture.block(light) * 3 + 15) / 4, (LightTexture.sky(light) * 3 + 15) / 4);
		return new ColumnInstance(x, z, bottom, top, u, fall + drift, packed);
	}

	/** Vanilla style snowfall for every snow column still left in the state. */
	public static void drawSnow(MultiBufferSource buffers, Vec3 cam, WeatherColumns state) {
		if (state.snowColumns.isEmpty()) {
			return;
		}
		VertexConsumer vc = buffers.getBuffer(AtmosRenderTypes.weather(SNOW));
		for (ColumnInstance c : state.snowColumns) {
			float cx = (float) (c.x() + 0.5 - cam.x), cz = (float) (c.z() + 0.5 - cam.z);
			float len = Mth.sqrt(cx * cx + cz * cz);
			float px = len < 0.3f ? 0.5f : -cz / len * 0.5f, pz = len < 0.3f ? 0 : cx / len * 0.5f;
			float d = len / state.radius;
			float alpha = ((1 - d * d) * 0.3f + 0.5f) * state.intensity;
			int color = argb(alpha);
			float yBottom = (float) (c.bottomY() - cam.y), yTop = (float) (c.topY() - cam.y);
			float vBottom = c.bottomY() * 0.25f + c.vOffset(), vTop = c.topY() * 0.25f + c.vOffset();
			vertex(vc, cx - px, yBottom, cz - pz, c.uOffset(), vBottom, color, c.lightCoords());
			vertex(vc, cx + px, yBottom, cz + pz, c.uOffset() + 1, vBottom, color, c.lightCoords());
			vertex(vc, cx + px, yTop, cz + pz, c.uOffset() + 1, vTop, color, c.lightCoords());
			vertex(vc, cx - px, yTop, cz - pz, c.uOffset(), vTop, color, c.lightCoords());
		}
		state.snowColumns.clear();
	}

	static int argb(float alpha) {
		return (int) (Mth.clamp(alpha, 0, 1) * 255) << 24 | 0xFFFFFF;
	}

	static void vertex(VertexConsumer vc, float x, float y, float z, float u, float v, int argb, int light) {
		vc.addVertex(x, y, z).setUv(u, v).setColor(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24).setLight(light);
	}
}

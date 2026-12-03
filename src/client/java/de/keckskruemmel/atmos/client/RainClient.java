package de.keckskruemmel.atmos.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

final class RainClient {
	static final String FOG = "atmos:rain";
	static final int MAX_SPLASHES = 10, RANGE = 14;

	private RainClient() {
	}

	static void tick(Minecraft mc, ClientLevel level, int ticks) {
		float rain = ClientWeather.active && StormClient.blizzard < 0.15f ? ClientWeather.rain(1f) : 0;
		AtmosFog.set(FOG, rain > 0.55f ? Mth.lerp((rain - 0.55f) / 0.45f, 400, 90) : AtmosFog.CLEAR);
		if (rain < 0.08f) {
			return;
		}
		RandomSource rnd = level.random;
		int splashes = Math.min(MAX_SPLASHES, 1 + (int) (rain * rain * 9));
		for (int i = 0; i < splashes; i++) {
			int x = (int) Math.floor(mc.player.getX() + (rnd.nextDouble() * 2 - 1) * RANGE), z = (int) Math.floor(mc.player.getZ() + (rnd.nextDouble() * 2 - 1) * RANGE);
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
			BlockPos pos = new BlockPos(x, y, z);
			if (level.getBiome(pos).value().getPrecipitationAt(pos, level.getSeaLevel()) != Biome.Precipitation.RAIN) {
				continue;
			}
			level.addParticle(ParticleTypes.RAIN, x + rnd.nextDouble(), y + 0.05, z + rnd.nextDouble(), 0, 0, 0);
			if (rain > 0.6f && rnd.nextFloat() < 0.5f) {
				level.addParticle(ParticleTypes.SPLASH, x + rnd.nextDouble(), y + 0.05, z + rnd.nextDouble(), 0, 0.02, 0);
			}
		}
		if (ticks % 12 == 0) {
			boolean roofed = !level.canSeeSky(BlockPos.containing(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ()));
			float volume = (0.08f + 0.4f * rain * rain) * (roofed ? 0.4f : 1);
			level.playLocalSound(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ(), roofed ? SoundEvents.WEATHER_RAIN : SoundEvents.WEATHER_RAIN_ABOVE,
					SoundSource.WEATHER, volume, 1.1f - 0.25f * rain, false);
		}
	}

	static void reset() {
		AtmosFog.clear(FOG);
	}
}

package de.keckskruemmel.atmos.client;

import java.util.function.Supplier;

import de.keckskruemmel.atmos.Atmos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

final class WindSound extends AbstractTickableSoundInstance {
	private static WindSound wind, storm;
	private final Minecraft mc;
	private final Supplier<Float> loudness;

	private WindSound(Minecraft mc, SoundEvent event, Supplier<Float> loudness) {
		super(event, SoundSource.WEATHER, SoundInstance.createUnseededRandom());
		this.mc = mc;
		this.loudness = loudness;
		this.looping = true;
		this.delay = 0;
		this.volume = 0.01f;
		this.relative = true;
		this.attenuation = SoundInstance.Attenuation.NONE;
	}

	private static float speed() {
		return (float) Math.sqrt(ClientWeather.windX * ClientWeather.windX + ClientWeather.windZ * ClientWeather.windZ);
	}

	private static float stormShare() {
		float blizzard = StormClient.blizzard > 0.05f ? 0.3f + 0.7f * StormClient.blizzard : 0;
		return Math.max(blizzard, clamp((speed() - 65) / 30));
	}

	private static float windLoudness() {
		return clamp((speed() - 30) / 40) * 0.75f * (1 - 0.8f * stormShare());
	}

	private static float stormLoudness() {
		return Math.max(stormShare() * Math.min(1, 0.55f + speed() / 200), NetherClient.howl());
	}

	private static float clamp(float v) {
		return Math.max(0, Math.min(1, v));
	}

	static void tick(Minecraft mc) {
		wind = keep(mc, wind, Atmos.WIND_SOUND, WindSound::windLoudness);
		storm = keep(mc, storm, Atmos.WIND_STRONG_SOUND, WindSound::stormLoudness);
	}

	private static WindSound keep(Minecraft mc, WindSound current, SoundEvent event, Supplier<Float> loudness) {
		if (loudness.get() > 0.02f && (current == null || current.isStopped())) {
			current = new WindSound(mc, event, loudness);
			mc.getSoundManager().play(current);
		}
		return current;
	}

	static void reset() {
		wind = storm = null;
	}

	@Override
	public void tick() {
		if (mc.level == null || mc.player == null) {
			stop();
			return;
		}
		boolean roofed = !mc.level.canSeeSky(BlockPos.containing(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ()));
		float gust = StormClient.gale > 80 && speed() > 1 ? Math.max(0.7f, Math.min(1.25f, StormClient.gale / speed())) : 1;
		float target = Math.min(1, loudness.get() * gust) * (roofed ? 0.35f : 1);
		volume += (target - volume) * 0.03f;
		pitch = (0.92f + Math.min(0.15f, speed() / 1000)) * (0.85f + 0.15f * gust) * (NetherClient.howl() > 0 ? NetherClient.pitch() : 1);
		if (target <= 0.02f && volume < 0.02f) {
			stop();
		}
	}
}

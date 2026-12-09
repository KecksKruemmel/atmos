package de.keckskruemmel.atmos.client;

import de.keckskruemmel.atmos.Atmos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;

public final class HailClient {
	static final int MAX_FALLING = 24, MAX_BOUNCING = 8, RANGE = 20;
	private static HailSound sound;

	private HailClient() {
	}

	public static boolean soundPlaying() {
		return sound != null && !sound.isStopped();
	}

	static void tick(Minecraft mc, ClientLevel level) {
		float size = ClientWeather.hail;
		if (size > 0) {
			particles(mc, level, size);
			if (!soundPlaying()) {
				sound = new HailSound(mc);
				mc.getSoundManager().play(sound);
			}
		}
	}

	static void reset() {
		sound = null;
	}

	private static void particles(Minecraft mc, ClientLevel level, float size) {
		RandomSource rnd = level.random;
		double px = mc.player.getX(), pz = mc.player.getZ();
		int falling = Math.min(MAX_FALLING, 5 + (int) (size * 3)), bouncing = Math.min(MAX_BOUNCING, 2 + (int) size);
		for (int i = 0; i < falling + bouncing; i++) {
			double x = px + (rnd.nextDouble() - 0.5) * 2 * RANGE, z = pz + (rnd.nextDouble() - 0.5) * 2 * RANGE;
			double ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
			if (i < falling) {
				level.addParticle(ParticleTypes.ITEM_SNOWBALL, x, ground + 3 + rnd.nextDouble() * 10, z, 0, -1.2, 0);
			} else {
				level.addParticle(ParticleTypes.ITEM_SNOWBALL, x, ground + 0.1, z, (rnd.nextDouble() - 0.5) * 0.1, 0.15 + rnd.nextDouble() * 0.1 * size, (rnd.nextDouble() - 0.5) * 0.1);
			}
		}
	}

	private static final class HailSound extends AbstractTickableSoundInstance {
		private final Minecraft mc;

		HailSound(Minecraft mc) {
			super(Atmos.HAIL_SOUND, SoundSource.WEATHER, SoundInstance.createUnseededRandom());
			this.mc = mc;
			this.looping = true;
			this.delay = 0;
			this.volume = 0.01f;
			this.relative = true;
			this.attenuation = SoundInstance.Attenuation.NONE;
		}

		@Override
		public void tick() {
			if (mc.level == null || mc.player == null) {
				stop();
				return;
			}
			float size = ClientWeather.hail;
			boolean roofed = !mc.level.canSeeSky(BlockPos.containing(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ()));
			float target = size > 0 ? Math.min(1, 0.25f + 0.12f * size) * (roofed ? 0.35f : 1) : 0;
			volume += (target - volume) * 0.1f;
			if (size <= 0 && volume < 0.02f) {
				stop();
			}
		}
	}
}
